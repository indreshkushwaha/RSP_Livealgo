package com.recurrentsolution.trading.domain.reconciliation;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Point-in-time broker positions and orders for reconciliation comparison.
 */
public record BrokerStateSnapshot(
        List<BrokerPosition> positions,
        List<BrokerOrderSnapshot> orders,
        Instant fetchedAt
) {
    public BrokerStateSnapshot {
        Objects.requireNonNull(positions, "positions must not be null");
        Objects.requireNonNull(orders, "orders must not be null");
        Objects.requireNonNull(fetchedAt, "fetchedAt must not be null");
        positions = List.copyOf(positions);
        orders = List.copyOf(orders);
    }
}
