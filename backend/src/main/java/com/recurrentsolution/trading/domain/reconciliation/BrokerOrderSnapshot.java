package com.recurrentsolution.trading.domain.reconciliation;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;

import java.util.Objects;

/**
 * Broker-reported order state used during reconciliation (domain-pure, no port types).
 */
public record BrokerOrderSnapshot(
        String brokerOrderId,
        String clientTag,
        Instrument instrument,
        String status,
        int filledQuantity,
        Money averagePrice,
        String rejectionReason,
        boolean isBuy
) {
    public BrokerOrderSnapshot {
        Objects.requireNonNull(brokerOrderId, "brokerOrderId must not be null");
        Objects.requireNonNull(status, "status must not be null");
    }
}
