package com.recurrentsolution.trading.domain.reconciliation;

import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunState;

import java.util.List;
import java.util.Objects;

/**
 * Application view of a run aggregate at a point in time (DB + in-memory run state).
 */
public record RunAggregateSnapshot(
        Run run,
        RunState state,
        List<Leg> legs,
        List<BrokerOrder> orders
) {
    public RunAggregateSnapshot {
        Objects.requireNonNull(run, "run must not be null");
        Objects.requireNonNull(legs, "legs must not be null");
        Objects.requireNonNull(orders, "orders must not be null");
        legs = List.copyOf(legs);
        orders = List.copyOf(orders);
    }
}
