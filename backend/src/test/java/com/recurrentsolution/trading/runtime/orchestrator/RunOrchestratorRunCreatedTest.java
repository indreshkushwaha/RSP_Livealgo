package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.application.port.*;
import com.recurrentsolution.trading.application.service.BrokerOrderUpdateResolver;
import com.recurrentsolution.trading.application.service.BrokerStateSnapshotBuilder;
import com.recurrentsolution.trading.application.service.RecoveryPlanner;
import com.recurrentsolution.trading.application.service.ReconciliationService;
import com.recurrentsolution.trading.application.service.RunAggregateSnapshotBuilder;
import com.recurrentsolution.trading.application.service.RunPersistenceService;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfigDefaults;
import com.recurrentsolution.trading.runtime.event.RunCreatedEvent;
import com.recurrentsolution.trading.runtime.market.InstrumentMasterService;
import com.recurrentsolution.trading.runtime.market.QuoteCache;
import com.recurrentsolution.trading.runtime.registry.TokenSubscriptionRegistry;
import com.recurrentsolution.trading.runtime.reconciliation.ReconciliationTimestampHolder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.time.LocalDate;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RunOrchestrator RunCreated cache bootstrap")
class RunOrchestratorRunCreatedTest {

    @Mock private RunRepository runRepository;
    @Mock private LegRepository legRepository;
    @Mock private OptionPairRepository optionPairRepository;
    @Mock private BrokerOrderRepository orderRepository;
    @Mock private BrokerSessionRepository sessionRepository;
    @Mock private AuditEventRepository auditRepository;
    @Mock private RunStateRepository runStateRepository;
    @Mock private ScheduledTaskRepository scheduledTaskRepository;
    @Mock private BrokerClient brokerClient;
    @Mock private QuoteCache quoteCache;
    @Mock private TokenSubscriptionRegistry subscriptionRegistry;
    @Mock private StrategyRegistry strategyRegistry;
    @Mock private InstrumentMasterService instrumentMasterService;
    @Mock private StrikeSelectionService strikeSelectionService;
    @Mock private BrokerOrderUpdateResolver orderUpdateResolver;
    @Mock private ApplicationEventPublisher applicationEventPublisher;

    private RunCache runCache;
    private RunOrchestrator orchestrator;
    private UUID runId;

    @BeforeEach
    void setUp() throws Exception {
        runCache = new RunCache();
        ReconciliationService reconciliationService = new ReconciliationService(
                runRepository, sessionRepository, applicationEventPublisher);
        RunPersistenceService runPersistenceService = new RunPersistenceService(
                runRepository, runStateRepository, legRepository, optionPairRepository, orderRepository);

        orchestrator = new RunOrchestrator(
                runRepository, legRepository, optionPairRepository, orderRepository,
                sessionRepository, auditRepository, runStateRepository, scheduledTaskRepository,
                brokerClient, quoteCache, subscriptionRegistry, strategyRegistry,
                instrumentMasterService, strikeSelectionService,
                new EnterSpreadEntryPlanner(), new RollPairEntryPlanner(),
                new PhaseSpreadContextFactory(), runCache, orderUpdateResolver,
                reconciliationService, new RecoveryPlanner(),
                mock(RunAggregateSnapshotBuilder.class),
                new BrokerStateSnapshotBuilder(brokerClient),
                new ReconciliationTimestampHolder(),
                new com.recurrentsolution.trading.runtime.reconciliation.RunReconciliationCache(),
                runPersistenceService);

        runId = UUID.randomUUID();
        injectSyncExecutor(runId);
    }

    @Test
    @DisplayName("onRunCreated loads live run into cache without restart")
    void onRunCreatedLoadsCache() {
        Run run = Run.reconstitute(
                runId, "SHORT_STRADDLE", "SENSEX", LocalDate.of(2026, 6, 12),
                Money.of("10000"), 1, 20,
                RunStatus.AWAITING_ENTRY,
                Money.ZERO, Money.ZERO, Money.ZERO,
                Instant.now(), null, Money.ZERO, null,
                null, null, 0,
                1L, Instant.now(), Instant.now(), "test-user",
                UUID.randomUUID(), PhaseSpreadConfigDefaults.platformDefault());

        when(runRepository.findById(runId)).thenReturn(Optional.of(run));
        when(strategyRegistry.exists("SHORT_STRADDLE")).thenReturn(true);
        when(legRepository.findByRunIdOrderByLegNumber(runId)).thenReturn(List.of());
        when(optionPairRepository.findByRunId(runId)).thenReturn(List.of());

        orchestrator.onRunCreated(new RunCreatedEvent(runId));

        assertThat(runCache.contains(runId)).isTrue();
        assertThat(runCache.get(runId)).isPresent();
        assertThat(runCache.get(runId).orElseThrow().run().status()).isEqualTo(RunStatus.AWAITING_ENTRY);
    }

    private void injectSyncExecutor(UUID runId) throws Exception {
        ExecutorService direct = new AbstractExecutorService() {
            private volatile boolean shutdown;
            @Override public void shutdown() { shutdown = true; }
            @Override public List<Runnable> shutdownNow() { shutdown = true; return List.of(); }
            @Override public boolean isShutdown() { return shutdown; }
            @Override public boolean isTerminated() { return shutdown; }
            @Override public boolean awaitTermination(long timeout, TimeUnit unit) { return true; }
            @Override public void execute(Runnable command) { command.run(); }
        };
        Field field = RunOrchestrator.class.getDeclaredField("runExecutors");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<UUID, ExecutorService> executors = (Map<UUID, ExecutorService>) field.get(orchestrator);
        executors.put(runId, direct);
    }
}
