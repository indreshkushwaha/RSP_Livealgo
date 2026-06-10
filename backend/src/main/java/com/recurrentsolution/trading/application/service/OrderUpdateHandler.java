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
import java.util.Objects;

/**
 * OrderUpdateHandler — reacts to Kite order status callbacks and persists state changes.
 */
@Service
public class OrderUpdateHandler {

    private static final Logger log = LoggerFactory.getLogger(OrderUpdateHandler.class);

    private final BrokerOrderRepository brokerOrderRepository;
    private final AuditEventRepository auditEventRepository;
    private final BrokerOrderUpdateResolver orderUpdateResolver;

    /** Spring proxy for @Transactional on retry callbacks. */
    private OrderUpdateHandler self;

    public OrderUpdateHandler(
            BrokerOrderRepository brokerOrderRepository,
            AuditEventRepository auditEventRepository,
            BrokerOrderUpdateResolver orderUpdateResolver) {
        this.brokerOrderRepository = brokerOrderRepository;
        this.auditEventRepository = auditEventRepository;
        this.orderUpdateResolver = orderUpdateResolver;
    }

    public void setSelf(OrderUpdateHandler self) {
        this.self = self;
    }

    @EventListener
    public void onOrderUpdate(OrderUpdateEvent event) {
        log.info("OrderUpdateHandler: received status=[{}] for brokerOrderId=[{}] symbol=[{}] filledQty={}",
                event.kiteStatus(), event.brokerOrderId(), event.tradingSymbol(), event.filledQuantity());

        orderUpdateResolver.resolveOrRetry(event, order -> self.applyResolved(event, order));
    }

    @Transactional
    public void applyResolved(OrderUpdateEvent event, BrokerOrder order) {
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

    private void applyStatusTransition(BrokerOrder order, OrderUpdateEvent event) {
        String kiteStatus = event.kiteStatus() == null ? "" : event.kiteStatus().toUpperCase();

        switch (kiteStatus) {
            case "COMPLETE" -> {
                Money avgPrice = parseMoneyOrZero(event.averagePrice());
                order.recordFillUpdate(event.filledQuantity(), avgPrice, event.receivedAt());
            }
            case "UPDATE" -> {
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
            auditEventRepository.saveSurvivingRollback(audit);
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
