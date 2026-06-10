package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.application.port.AuditEventRepository;
import com.recurrentsolution.trading.application.port.BrokerClient;
import com.recurrentsolution.trading.application.port.BrokerOrderRepository;
import com.recurrentsolution.trading.application.port.BrokerSessionRepository;
import com.recurrentsolution.trading.application.port.RunRepository;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.audit.AuditEvent;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.order.BrokerOrderStatus;
import com.recurrentsolution.trading.runtime.event.OrderUpdateEvent;
import com.recurrentsolution.trading.shared.exception.BrokerException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * ReconciliationService — scheduled safety net that catches missed order status transitions.
 *
 * <h2>Why reconciliation is necessary</h2>
 * <p>The primary order update path is the {@code KiteWebSocketAdapter}'s
 * {@code OnOrderUpdate} listener. But this reactive path has gaps:</p>
 * <ol>
 *   <li><strong>Application restart</strong> — fills that occurred while the app was
 *       down are never received over WS. The order is stuck in {@code OPEN}.</li>
 *   <li><strong>WS disconnect</strong> — a brief network interruption between placement
 *       and fill means the fill callback is lost permanently.</li>
 *   <li><strong>Startup catch-up</strong> — on restart, the WS reconnects from "now",
 *       not from the last message. Historical fills are not replayed.</li>
 * </ol>
 * <p>This service provides a polling-based catch-up. Every reconciliation interval
 * (default 60s), it asks Kite's REST API for the current status of every non-terminal
 * order and applies any missed transitions.</p>
 *
 * <h2>Transaction discipline — broker calls never inside @Transactional</h2>
 * <p>The outer {@link #reconcile()} method is NOT {@code @Transactional}. It:</p>
 * <ol>
 *   <li>Reads non-terminal orders from DB — the repository method opens and closes
 *       its own short-lived transaction.</li>
 *   <li>For each order, calls {@code brokerClient.fetchOrderStatus()} — network call,
 *       no database connection held.</li>
 *   <li>If a transition is needed, calls {@link #applyUpdate(BrokerOrder, BrokerClient.OrderStatusResponse)}
 *       via the Spring proxy (self-reference) — this opens a NEW transaction for only
 *       the DB writes, ensuring each order's update is committed independently.</li>
 * </ol>
 * <p>This structure guarantees: a failure on order N does not roll back the updates
 * already applied to orders 1..N-1.</p>
 *
 * <h2>PENDING_PLACEMENT orders</h2>
 * <p>Orders stuck in {@code PENDING_PLACEMENT} have no {@code brokerOrderId} — the
 * Kite API call itself failed. We cannot query Kite for their status. This service
 * logs them at WARN level so an operator can investigate. Future phases may implement
 * automatic re-placement for these orders if the strategy permits it.</p>
 *
 * <h2>Idempotency</h2>
 * <p>{@link #applyUpdate} re-fetches the order by ID before applying a transition.
 * This handles the race condition where {@code OrderUpdateHandler} has already applied
 * the transition between when we loaded the order list and when we call {@code applyUpdate}.
 * If the order is already in a terminal state when we re-fetch, we skip it silently.</p>
 *
 * <h2>Self-injection pattern</h2>
 * <p>{@link #applyUpdate} is {@code @Transactional}. Spring's AOP proxy does not
 * intercept self-calls. The {@code self} reference is the Spring-managed proxy,
 * injected by {@code UseCaseConfig.configureSelfReferences()} after construction.</p>
 *
 * <h2>Architecture note</h2>
 * Application layer — orchestrates application ports ({@link BrokerOrderRepository},
 * {@link BrokerClient}, {@link AuditEventRepository}) with no direct Spring Data or
 * infrastructure imports.
 */
@Service
public class ReconciliationService {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationService.class);

    /** Statuses that still require polling. Terminal statuses are excluded. */
    private static final List<BrokerOrderStatus> RECONCILABLE_STATUSES = List.of(
            BrokerOrderStatus.OPEN,
            BrokerOrderStatus.PARTIAL
    );

    private final BrokerOrderRepository  brokerOrderRepository;
    private final RunRepository          runRepository;
    private final BrokerClient           brokerClient;
    private final BrokerSessionRepository sessionRepository;
    private final AuditEventRepository   auditEventRepository;
    private final ApplicationEventPublisher eventPublisher;

    /** Spring proxy — enables @Transactional on applyUpdate() when called from reconcile(). */
    private ReconciliationService self;

    private static final Duration PENDING_PLACEMENT_GRACE = Duration.ofSeconds(5);

    public ReconciliationService(
            BrokerOrderRepository brokerOrderRepository,
            RunRepository runRepository,
            BrokerClient brokerClient,
            BrokerSessionRepository sessionRepository,
            AuditEventRepository auditEventRepository,
            ApplicationEventPublisher eventPublisher) {
        this.brokerOrderRepository = brokerOrderRepository;
        this.runRepository         = runRepository;
        this.brokerClient          = brokerClient;
        this.sessionRepository     = sessionRepository;
        this.auditEventRepository  = auditEventRepository;
        this.eventPublisher        = eventPublisher;
    }

    /** Called by {@code UseCaseConfig} to inject the Spring-managed proxy. */
    public void setSelf(ReconciliationService self) {
        this.self = self;
    }

    // ── Scheduled entry point ─────────────────────────────────────────────────

    /**
     * Main reconciliation loop. Runs every {@code app.trading.reconciliation.interval-ms}
     * (default 60 seconds) after the previous run completes (fixed-delay semantics).
     *
     * <p>This method is intentionally NOT {@code @Transactional} — broker calls
     * must never execute inside a DB transaction.</p>
     */
    @Scheduled(fixedDelayString = "${app.trading.reconciliation.interval-ms:60000}")
    public void reconcile() {
        // Skip if no active broker session — nothing to poll
        if (sessionRepository.findActiveSession().isEmpty()) {
            log.trace("ReconciliationService: no active session — skipping reconciliation cycle");
            return;
        }

        // Log any stuck PENDING_PLACEMENT orders (no brokerOrderId — cannot query Kite)
        warnPendingPlacementOrders();

        // Load all OPEN/PARTIAL orders that may have missed a WS callback
        List<BrokerOrder> candidates = brokerOrderRepository.findByStatusIn(RECONCILABLE_STATUSES);

        if (candidates.isEmpty()) {
            log.trace("ReconciliationService: no open/partial orders to reconcile");
            return;
        }

        log.info("ReconciliationService: checking {} open/partial order(s)", candidates.size());

        int updated = 0;
        int errors  = 0;

        for (BrokerOrder order : candidates) {
            try {
                // Broker call — NO transaction open at this point
                BrokerClient.OrderStatusResponse response =
                        brokerClient.fetchOrderStatus(order.brokerOrderId());

                // Transactional write — via self proxy to honour Spring AOP
                boolean changed = self.applyUpdate(order.id(), response);
                if (changed) updated++;

            } catch (BrokerException e) {
                // Network error or session expired — log and continue with next order
                log.error("ReconciliationService: broker error for order [{}]: {}",
                        order.brokerOrderId(), e.getMessage());
                errors++;
            } catch (Exception e) {
                log.error("ReconciliationService: unexpected error for order [{}]: {}",
                        order.brokerOrderId(), e.getMessage(), e);
                errors++;
            }
        }

        if (updated > 0 || errors > 0) {
            log.info("ReconciliationService: cycle complete — updated={} errors={} of {} total",
                    updated, errors, candidates.size());
        }
    }

    // ── Transactional update (called via self proxy) ─────────────────────────

    /**
     * Re-fetch the order from DB, compare with the Kite response, and apply any
     * missed transition. Opens a new transaction — independent of any caller transaction.
     *
     * <p>Called via {@code self} proxy, NOT via {@code this}.</p>
     *
     * @param orderId   the internal UUID of the order to update
     * @param response  the current status from Kite's REST API
     * @return {@code true} if a transition was applied and the order was saved
     */
    @Transactional
    public boolean applyUpdate(java.util.UUID orderId, BrokerClient.OrderStatusResponse response) {
        Optional<BrokerOrder> opt = brokerOrderRepository.findById(orderId);
        if (opt.isEmpty()) {
            log.warn("ReconciliationService.applyUpdate: order [{}] not found — skipping", orderId);
            return false;
        }

        BrokerOrder order = opt.get();

        // If OrderUpdateHandler already applied the transition since we loaded the list, skip
        if (order.isTerminal()) {
            log.debug("ReconciliationService.applyUpdate: order [{}] already terminal [{}] — skipping",
                    order.brokerOrderId(), order.status());
            return false;
        }

        boolean changed = applyTransition(order, response);
        if (!changed) {
            return false;
        }

        brokerOrderRepository.save(order);

        persistReconciliationAudit(order, response);

        if (order.isTerminal()) {
            publishOrderUpdateEvent(order, response);
        }

        log.info("ReconciliationService: order [{}] reconciled to status [{}]",
                order.brokerOrderId(), order.status());
        return true;
    }

    private void publishOrderUpdateEvent(BrokerOrder order, BrokerClient.OrderStatusResponse response) {
        String avgPrice = response.averagePrice() != null
                ? response.averagePrice().amount().toPlainString()
                : null;
        eventPublisher.publishEvent(new OrderUpdateEvent(
                order.brokerOrderId(),
                response.status(),
                response.filledQuantity(),
                avgPrice,
                response.rejectionReason(),
                order.instrument().tradingSymbol(),
                Instant.now(),
                null
        ));
    }

    // ── Domain transition logic ──────────────────────────────────────────────

    /**
     * Map Kite's REST status string to the appropriate domain method call.
     * Returns {@code true} if a transition was applied.
     */
    private boolean applyTransition(BrokerOrder order, BrokerClient.OrderStatusResponse response) {
        String kiteStatus = response.status() == null ? "" : response.status().toUpperCase();

        return switch (kiteStatus) {
            case "COMPLETE" -> {
                if (!order.isFullyFilled()) {
                    Money avgPrice = response.averagePrice() != null
                            ? response.averagePrice() : Money.ZERO;
                    order.recordFillUpdate(response.filledQuantity(), avgPrice, Instant.now());
                    yield true;
                }
                yield false;
            }
            case "REJECTED" -> {
                if (order.status() != BrokerOrderStatus.REJECTED) {
                    String reason = response.rejectionReason() != null
                            ? response.rejectionReason() : "Rejected by exchange";
                    order.recordRejected(reason);
                    yield true;
                }
                yield false;
            }
            case "CANCELLED" -> {
                if (order.status() != BrokerOrderStatus.CANCELLED) {
                    order.recordCancelled();
                    yield true;
                }
                yield false;
            }
            case "UPDATE" -> {
                // Partial fill
                if (response.filledQuantity() > 0
                        && response.filledQuantity() > order.filledQuantity()) {
                    Money avgPrice = response.averagePrice() != null
                            ? response.averagePrice() : Money.ZERO;
                    order.recordFillUpdate(response.filledQuantity(), avgPrice, Instant.now());
                    yield true;
                }
                yield false;
            }
            default -> {
                // OPEN or other non-terminal Kite status — no transition needed
                log.trace("ReconciliationService: order [{}] still in Kite status [{}] — no change",
                        order.brokerOrderId(), kiteStatus);
                yield false;
            }
        };
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    /**
     * Log any orders stuck in PENDING_PLACEMENT as WARN. These have no brokerOrderId
     * and cannot be queried via Kite REST. They require manual operator review.
     */
    private void warnPendingPlacementOrders() {
        List<BrokerOrder> stuck = brokerOrderRepository.findByStatusIn(
                List.of(BrokerOrderStatus.PENDING_PLACEMENT));
        for (BrokerOrder order : stuck) {
            if (Duration.between(order.createdAt(), Instant.now()).compareTo(PENDING_PLACEMENT_GRACE) < 0) {
                continue;
            }
            if (runRepository.findById(order.runId())
                    .map(r -> r.status() == RunStatus.COMPLETED)
                    .orElse(false)) {
                continue;
            }
            log.warn("ReconciliationService: order [{}] for run [{}] is stuck in PENDING_PLACEMENT" +
                     " — brokerOrderId is null, cannot query Kite. Manual review required.",
                    order.id(), order.runId());
        }
    }

    /**
     * Append a reconciliation audit event for the applied transition.
     * Failures here are logged but do not fail the order update.
     */
    private void persistReconciliationAudit(BrokerOrder order,
                                             BrokerClient.OrderStatusResponse response) {
        try {
            String message = String.format(
                    "Reconciliation: order [%s] updated to [%s] (Kite reported [%s])",
                    order.brokerOrderId(), order.status(), response.status());

            String data = String.format(
                    "{\"brokerOrderId\":\"%s\",\"previousStatus\":\"%s\",\"kiteStatus\":\"%s\",\"filledQty\":%d}",
                    order.brokerOrderId(), order.status(), response.status(), response.filledQuantity());

            auditEventRepository.save(
                    AuditEvent.reconciliationEvent(order.runId(), message, "INFO", data));
        } catch (Exception e) {
            log.error("ReconciliationService: failed to persist audit event for order [{}]: {}",
                    order.brokerOrderId(), e.getMessage());
        }
    }
}
