package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.application.port.AuditEventRepository;
import com.recurrentsolution.trading.application.port.BrokerOrderRepository;
import com.recurrentsolution.trading.domain.audit.AuditEvent;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.runtime.event.OrderUpdateEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

/**
 * OrderUpdateHandler — reacts to Kite order status callbacks and persists state changes.
 *
 * <h2>Responsibility</h2>
 * <p>This service is the single consumer of {@link OrderUpdateEvent}. When Kite's
 * WebSocket fires an order update (fill, partial fill, rejection, cancellation),
 * this handler:</p>
 * <ol>
 *   <li>Looks up the {@link BrokerOrder} by {@code brokerOrderId}.</li>
 *   <li>Calls the appropriate domain method ({@code recordFillUpdate}, {@code recordRejected},
 *       {@code recordCancelled}) to update the domain object.</li>
 *   <li>Persists the updated order.</li>
 *   <li>Appends an {@link AuditEvent} for traceability.</li>
 * </ol>
 *
 * <h2>Kite status strings</h2>
 * <p>Kite's {@code Order.status} field uses the following values relevant to us:</p>
 * <ul>
 *   <li>{@code "OPEN"} — order is live on the exchange, not yet filled</li>
 *   <li>{@code "COMPLETE"} — order is fully filled</li>
 *   <li>{@code "REJECTED"} — exchange rejected the order</li>
 *   <li>{@code "CANCELLED"} — order was cancelled (by us or EOD auto-cancel)</li>
 *   <li>{@code "UPDATE"} — partial fill in progress</li>
 *   <li>{@code "AMO REQ RECEIVED"} / {@code "MODIFY VALIDATION PENDING"} etc. — rare, treated as OPEN</li>
 * </ul>
 *
 * <h2>Missing order handling</h2>
 * <p>If the {@code brokerOrderId} is not found in the database, the update is logged as
 * a warning but not thrown as an error. This handles the rare race condition where the
 * fill callback arrives before the order-placement response is persisted. The reconciliation
 * service (Phase 14) will re-check all open orders against Kite's REST API and catch any
 * missed transitions.</p>
 *
 * <h2>Transaction isolation</h2>
 * <p>This method runs in its own {@code @Transactional} context. If the DB write fails,
 * the whole transaction rolls back — but the Kite WS callback has already been consumed.
 * The reconciliation service will re-sync on the next poll cycle.</p>
 *
 * <h2>Architecture note</h2>
 * Application layer — listens to runtime events, calls domain methods, writes via ports.
 * Must NOT import any {@code infrastructure} or {@code com.zerodhatech.*} classes.
 */
@Service
public class OrderUpdateHandler {

    private static final Logger log = LoggerFactory.getLogger(OrderUpdateHandler.class);

    private final BrokerOrderRepository brokerOrderRepository;
    private final AuditEventRepository  auditEventRepository;

    public OrderUpdateHandler(
            BrokerOrderRepository brokerOrderRepository,
            AuditEventRepository  auditEventRepository) {
        this.brokerOrderRepository = brokerOrderRepository;
        this.auditEventRepository  = auditEventRepository;
    }

    /**
     * Handle a real-time order status update from the Kite WebSocket.
     *
     * <p>Called on the Kite WS callback thread via Spring's synchronous event dispatch.
     * Opens a short-lived transaction to update and persist the {@link BrokerOrder}.</p>
     *
     * @param event  the order update — never null
     */
    @EventListener
    @Transactional
    public void onOrderUpdate(OrderUpdateEvent event) {
        log.info("OrderUpdateHandler: received status=[{}] for brokerOrderId=[{}] symbol=[{}] filledQty={}",
                event.kiteStatus(), event.brokerOrderId(), event.tradingSymbol(), event.filledQuantity());

        Optional<BrokerOrder> orderOpt = brokerOrderRepository.findByBrokerOrderId(event.brokerOrderId());

        if (orderOpt.isEmpty()) {
            log.warn("OrderUpdateHandler: brokerOrderId=[{}] not found in DB — " +
                     "update will be caught by reconciliation", event.brokerOrderId());
            return;
        }

        BrokerOrder order = orderOpt.get();

        if (order.isTerminal()) {
            log.debug("OrderUpdateHandler: order [{}] is already in terminal state [{}] — ignoring duplicate callback",
                    event.brokerOrderId(), order.status());
            return;
        }

        applyStatusTransition(order, event);

        BrokerOrder saved = brokerOrderRepository.save(order);
        persistAuditEvent(saved, event);

        log.info("OrderUpdateHandler: order [{}] updated to status=[{}]",
                event.brokerOrderId(), saved.status());
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    /**
     * Apply the appropriate domain transition based on Kite's status string.
     */
    private void applyStatusTransition(BrokerOrder order, OrderUpdateEvent event) {
        String kiteStatus = event.kiteStatus() == null ? "" : event.kiteStatus().toUpperCase();

        switch (kiteStatus) {
            case "COMPLETE" -> {
                Money avgPrice = parseMoneyOrZero(event.averagePrice());
                order.recordFillUpdate(event.filledQuantity(), avgPrice, event.receivedAt());
            }
            case "UPDATE" -> {
                // Partial fill — update quantity and price but don't mark terminal
                if (event.filledQuantity() > 0) {
                    Money avgPrice = parseMoneyOrZero(event.averagePrice());
                    order.recordFillUpdate(event.filledQuantity(), avgPrice, event.receivedAt());
                }
            }
            case "REJECTED" -> {
                String reason = event.statusMessage() != null ? event.statusMessage() : "Rejected by exchange";
                order.recordRejected(reason);
            }
            case "CANCELLED" -> order.recordCancelled();
            default -> log.debug("OrderUpdateHandler: unhandled Kite status [{}] for order [{}] — no transition applied",
                    kiteStatus, event.brokerOrderId());
        }
    }

    /**
     * Write an audit trail entry for the order transition.
     * Uses {@code Propagation.REQUIRES_NEW} via the port to ensure the audit event
     * is persisted independently of the main transaction.
     */
    private void persistAuditEvent(BrokerOrder order, OrderUpdateEvent event) {
        try {
            AuditEvent audit = switch (order.status()) {
                case COMPLETE -> AuditEvent.orderFilled(
                        order.runId(),
                        order.brokerOrderId(),
                        order.instrument().tradingSymbol(),
                        order.filledQuantity(),
                        order.averagePrice());
                case REJECTED -> AuditEvent.orderRejected(
                        order.runId(),
                        order.brokerOrderId(),
                        order.instrument().tradingSymbol(),
                        order.statusMessage());
                default -> AuditEvent.reconciliationEvent(
                        order.runId(),
                        "Order status update: " + order.brokerOrderId() + " → " + order.status(),
                        "INFO",
                        "{\"brokerOrderId\":\"" + order.brokerOrderId()
                        + "\",\"status\":\"" + order.status() + "\"}");
            };
            auditEventRepository.save(audit);
        } catch (Exception e) {
            log.error("OrderUpdateHandler: failed to persist audit event for order [{}]: {}",
                    order.brokerOrderId(), e.getMessage(), e);
        }
    }

    private static Money parseMoneyOrZero(String value) {
        if (value == null || value.isBlank()) return Money.ZERO;
        try {
            return Money.of(new BigDecimal(value.strip()));
        } catch (NumberFormatException e) {
            log.warn("OrderUpdateHandler: could not parse averagePrice '{}' as Money — using ZERO", value);
            return Money.ZERO;
        }
    }
}
