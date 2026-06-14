package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.application.port.BrokerSessionRepository;
import com.recurrentsolution.trading.application.port.RunRepository;
import com.recurrentsolution.trading.domain.reconciliation.BrokerStateSnapshot;
import com.recurrentsolution.trading.domain.reconciliation.ReconciliationResult;
import com.recurrentsolution.trading.domain.reconciliation.ReconciliationStatus;
import com.recurrentsolution.trading.domain.reconciliation.ReconciliationTrigger;
import com.recurrentsolution.trading.domain.reconciliation.RunAggregateSnapshot;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.runtime.event.ReconciliationRequestedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * ReconciliationService — pure comparison of run aggregate vs broker snapshots.
 *
 * <p>Does not mutate application state. Recovery is executed by {@code RunOrchestrator}
 * in response to {@link ReconciliationRequestedEvent}.</p>
 */
@Service
public class ReconciliationService {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationService.class);

    private final RunRepository runRepository;
    private final BrokerSessionRepository sessionRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final PositionComparator positionComparator;
    private final OrderComparator orderComparator;

    public ReconciliationService(
            RunRepository runRepository,
            BrokerSessionRepository sessionRepository,
            ApplicationEventPublisher eventPublisher) {
        this.runRepository = runRepository;
        this.sessionRepository = sessionRepository;
        this.eventPublisher = eventPublisher;
        this.positionComparator = new PositionComparator();
        this.orderComparator = new OrderComparator();
    }

    /**
     * Pure comparison — broker truth vs aggregate. No side effects.
     */
    public ReconciliationResult reconcile(RunAggregateSnapshot aggregate, BrokerStateSnapshot broker) {
        Instant comparedAt = Instant.now();
        List<com.recurrentsolution.trading.domain.reconciliation.Mismatch> mismatches = new ArrayList<>();

        mismatches.addAll(positionComparator.compare(aggregate.legs(), broker.positions()));
        mismatches.addAll(orderComparator.compare(aggregate.orders(), broker.orders()));

        if (mismatches.isEmpty()) {
            return ReconciliationResult.matched(comparedAt);
        }
        return ReconciliationResult.mismatch(mismatches, comparedAt);
    }

    /**
     * Periodic trigger — publishes reconciliation events for all live runs.
     */
    @Scheduled(fixedDelayString = "${app.trading.reconciliation.interval-ms:60000}")
    public void reconcileAllLiveRuns() {
        if (sessionRepository.findActiveSession().isEmpty()) {
            log.trace("ReconciliationService: no active session — skipping periodic reconciliation");
            return;
        }

        var liveRuns = runRepository.findByStatusIn(RunStatus.liveStatuses());
        if (liveRuns.isEmpty()) {
            log.trace("ReconciliationService: no live runs to reconcile");
            return;
        }

        log.debug("ReconciliationService: publishing periodic reconciliation for {} run(s)", liveRuns.size());
        for (var run : liveRuns) {
            eventPublisher.publishEvent(
                    new ReconciliationRequestedEvent(run.id(), ReconciliationTrigger.PERIODIC));
        }
    }

    public void requestReconciliation(java.util.UUID runId, ReconciliationTrigger trigger) {
        eventPublisher.publishEvent(new ReconciliationRequestedEvent(runId, trigger));
    }
}
