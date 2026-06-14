package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.application.port.*;
import com.recurrentsolution.trading.application.service.BrokerOrderUpdateResolver;
import com.recurrentsolution.trading.application.service.BrokerStateSnapshotBuilder;
import com.recurrentsolution.trading.application.service.RecoveryPlanner;
import com.recurrentsolution.trading.application.service.ReconciliationService;
import com.recurrentsolution.trading.application.service.RunAggregateSnapshotBuilder;
import com.recurrentsolution.trading.application.service.RunPersistenceService;
import com.recurrentsolution.trading.runtime.market.InstrumentMasterService;
import com.recurrentsolution.trading.runtime.market.QuoteCache;
import com.recurrentsolution.trading.runtime.registry.TokenSubscriptionRegistry;
import com.recurrentsolution.trading.runtime.reconciliation.RunReconciliationCache;
import com.recurrentsolution.trading.runtime.reconciliation.ReconciliationTimestampHolder;
import static org.mockito.Mockito.mock;

/**
 * Shared wiring for {@link RunOrchestrator} unit tests.
 */
public final class RunOrchestratorTestSupport {

    private RunOrchestratorTestSupport() {}

    public static RunOrchestrator create(
            RunRepository runRepository,
            LegRepository legRepository,
            OptionPairRepository optionPairRepository,
            BrokerOrderRepository orderRepository,
            BrokerSessionRepository sessionRepository,
            AuditEventRepository auditRepository,
            RunStateRepository runStateRepository,
            ScheduledTaskRepository scheduledTaskRepository,
            BrokerClient brokerClient,
            QuoteCache quoteCache,
            TokenSubscriptionRegistry subscriptionRegistry,
            StrategyRegistry strategyRegistry,
            InstrumentMasterService instrumentMasterService,
            StrikeSelectionService strikeSelectionService,
            EnterSpreadEntryPlanner enterSpreadEntryPlanner,
            RollPairEntryPlanner rollPairEntryPlanner,
            PhaseSpreadContextFactory phaseSpreadContextFactory,
            RunCache runCache,
            BrokerOrderUpdateResolver orderUpdateResolver) {
        RunPersistenceService runPersistenceService = new RunPersistenceService(
                runRepository, runStateRepository, legRepository, optionPairRepository, orderRepository);

        return new RunOrchestrator(
                runRepository, legRepository, optionPairRepository, orderRepository,
                sessionRepository, auditRepository, runStateRepository, scheduledTaskRepository,
                brokerClient, quoteCache, subscriptionRegistry, strategyRegistry,
                instrumentMasterService, strikeSelectionService, enterSpreadEntryPlanner,
                rollPairEntryPlanner, phaseSpreadContextFactory, runCache, orderUpdateResolver,
                mock(ReconciliationService.class),
                new RecoveryPlanner(),
                mock(RunAggregateSnapshotBuilder.class),
                new BrokerStateSnapshotBuilder(brokerClient),
                new ReconciliationTimestampHolder(),
                new RunReconciliationCache(),
                runPersistenceService
        );
    }
}
