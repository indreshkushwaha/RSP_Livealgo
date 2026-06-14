package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.runtime.event.OrderUpdateEvent;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Pure order status transitions from Kite events — used by {@code RunOrchestrator} only.
 */
public final class OrderUpdateApplier {

    private OrderUpdateApplier() {}

    /**
     * Apply broker status to the order. Returns {@code true} if the order was mutated.
     */
    public static boolean applyEventTransition(BrokerOrder order, OrderUpdateEvent event) {
        if (order.isTerminal()) {
            return false;
        }
        String kiteStatus = event.kiteStatus() == null ? "" : event.kiteStatus().toUpperCase();

        return switch (kiteStatus) {
            case "COMPLETE" -> {
                Money avgPrice = parseMoneyOrZero(event.averagePrice());
                order.recordFillUpdate(event.filledQuantity(), avgPrice, event.receivedAt());
                yield true;
            }
            case "UPDATE" -> {
                if (event.filledQuantity() > order.filledQuantity()) {
                    Money avgPrice = parseMoneyOrZero(event.averagePrice());
                    order.recordFillUpdate(event.filledQuantity(), avgPrice, event.receivedAt());
                    yield true;
                }
                yield false;
            }
            case "REJECTED" -> {
                String reason = event.statusMessage() != null ? event.statusMessage() : "Rejected by exchange";
                order.recordRejected(reason);
                yield true;
            }
            case "CANCELLED" -> {
                order.recordCancelled();
                yield true;
            }
            default -> false;
        };
    }

    public static OrderUpdateEvent fromBrokerSnapshot(
            BrokerOrder order,
            String status,
            int filledQty,
            Money averagePrice,
            String rejectionReason,
            String clientTag) {
        String avgPrice = averagePrice != null ? averagePrice.amount().toPlainString() : null;
        return new OrderUpdateEvent(
                order.brokerOrderId(),
                status,
                filledQty,
                avgPrice,
                rejectionReason,
                order.instrument().tradingSymbol(),
                Instant.now(),
                clientTag);
    }

    public static OrderUpdateEvent fromBrokerResponse(
            BrokerOrder order,
            com.recurrentsolution.trading.application.port.BrokerClient.OrderStatusResponse response) {
        String avgPrice = response.averagePrice() != null
                ? response.averagePrice().amount().toPlainString() : null;
        return new OrderUpdateEvent(
                order.brokerOrderId(),
                response.status(),
                response.filledQuantity(),
                avgPrice,
                response.rejectionReason(),
                order.instrument().tradingSymbol(),
                Instant.now(),
                response.clientTag());
    }

    private static Money parseMoneyOrZero(String value) {
        if (value == null || value.isBlank()) return Money.ZERO;
        try {
            return Money.of(new BigDecimal(value.strip()));
        } catch (NumberFormatException e) {
            return Money.ZERO;
        }
    }
}
