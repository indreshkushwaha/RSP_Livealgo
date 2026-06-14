package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.application.port.BrokerClient;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.order.BrokerOrderStatus;
import com.recurrentsolution.trading.domain.reconciliation.BrokerOrderSnapshot;

import java.time.Instant;

/**
 * Shared order status transition logic for reconciliation SYNC_STATUS recovery.
 */
public final class OrderTransitionHelper {

    private OrderTransitionHelper() {}

    public static boolean applyTransition(BrokerOrder order, BrokerClient.OrderStatusResponse response) {
        return applyTransition(order, toSnapshot(response));
    }

    public static boolean applyTransition(BrokerOrder order, BrokerOrderSnapshot response) {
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
                if (response.filledQuantity() > 0
                        && response.filledQuantity() > order.filledQuantity()) {
                    Money avgPrice = response.averagePrice() != null
                            ? response.averagePrice() : Money.ZERO;
                    order.recordFillUpdate(response.filledQuantity(), avgPrice, Instant.now());
                    yield true;
                }
                yield false;
            }
            default -> false;
        };
    }

    public static BrokerOrderSnapshot toSnapshot(BrokerClient.OrderStatusResponse response) {
        return BrokerSnapshotMapper.toOrderSnapshot(response);
    }
}
