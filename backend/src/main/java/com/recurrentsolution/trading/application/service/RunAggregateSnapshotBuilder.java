package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.application.port.BrokerOrderRepository;
import com.recurrentsolution.trading.application.port.LegRepository;
import com.recurrentsolution.trading.application.port.RunStateRepository;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.order.BrokerOrderStatus;
import com.recurrentsolution.trading.domain.reconciliation.RunAggregateSnapshot;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunState;

import java.util.List;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Builds {@link RunAggregateSnapshot} from persistent storage.
 */
@Component
public class RunAggregateSnapshotBuilder {

    private static final List<BrokerOrderStatus> NON_TERMINAL = List.of(
            BrokerOrderStatus.PENDING_PLACEMENT,
            BrokerOrderStatus.OPEN,
            BrokerOrderStatus.PARTIAL,
            BrokerOrderStatus.PLACEMENT_FAILED
    );

    private final LegRepository legRepository;
    private final BrokerOrderRepository orderRepository;
    private final RunStateRepository runStateRepository;

    public RunAggregateSnapshotBuilder(
            LegRepository legRepository,
            BrokerOrderRepository orderRepository,
            RunStateRepository runStateRepository) {
        this.legRepository = legRepository;
        this.orderRepository = orderRepository;
        this.runStateRepository = runStateRepository;
    }

    public RunAggregateSnapshot build(Run run) {
        UUID runId = run.id();
        var legs = legRepository.findByRunIdOrderByLegNumber(runId);
        var orders = orderRepository.findByRunIdOrderByCreatedAt(runId).stream()
                .filter(o -> NON_TERMINAL.contains(o.status())
                        || o.status() == BrokerOrderStatus.COMPLETE)
                .toList();

        RunState latestState = runStateRepository.findByRunIdOrderByTransitionedAt(runId).stream()
                .reduce((first, second) -> second)
                .orElse(null);

        return new RunAggregateSnapshot(run, latestState, legs, orders);
    }
}
