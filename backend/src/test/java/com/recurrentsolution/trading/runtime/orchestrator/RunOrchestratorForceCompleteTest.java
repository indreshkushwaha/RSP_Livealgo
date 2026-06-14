package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.application.port.*;
import com.recurrentsolution.trading.application.service.BrokerOrderUpdateResolver;
import com.recurrentsolution.trading.application.usecase.ForceCompleteRunUseCase.ForceCompleteRequestedEvent;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.leg.LegStatus;
import com.recurrentsolution.trading.domain.leg.OptionType;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfigDefaults;
import com.recurrentsolution.trading.runtime.market.InstrumentMasterService;
import com.recurrentsolution.trading.runtime.market.QuoteCache;
import com.recurrentsolution.trading.runtime.registry.TokenSubscriptionRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RunOrchestrator force-complete")
class RunOrchestratorForceCompleteTest {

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

    private final EnterSpreadEntryPlanner enterSpreadEntryPlanner = new EnterSpreadEntryPlanner();
    private final RollPairEntryPlanner rollPairEntryPlanner = new RollPairEntryPlanner();
    private final PhaseSpreadContextFactory phaseSpreadContextFactory = new PhaseSpreadContextFactory();
    private RunCache runCache;
    private RunOrchestrator orchestrator;

    private Run run;
    private UUID runId;
    private Leg openLeg;

    @BeforeEach
    void setUp() throws Exception {
        runCache = new RunCache();
        orchestrator = RunOrchestratorTestSupport.create(
                runRepository, legRepository, optionPairRepository, orderRepository,
                sessionRepository, auditRepository, runStateRepository, scheduledTaskRepository, brokerClient,
                quoteCache, subscriptionRegistry, strategyRegistry,
                instrumentMasterService, strikeSelectionService, enterSpreadEntryPlanner,
                rollPairEntryPlanner, phaseSpreadContextFactory, runCache, orderUpdateResolver
        );

        run = Run.create("PHASE_SPREAD", "SENSEX", LocalDate.of(2026, 6, 12),
                Money.of("10000"), 1, 20, "test-user");
        runId = run.id();

        openLeg = Leg.create(runId, 1,
                Instrument.of(12345L, "SENSEX2560979000CE", "BFO"),
                OptionType.CE, false, 20, Money.of(79000), LocalDate.of(2026, 6, 12));
        openLeg.recordEntryOrderPlaced(UUID.randomUUID());
        openLeg.recordEntryFilled(Money.of("100"), java.time.Instant.now());

        runCache.put(run, List.of(openLeg), List.of());
        when(runRepository.save(any(Run.class))).thenAnswer(inv -> inv.getArgument(0));

        injectSyncExecutor(runId);
    }

    @Test
    @DisplayName("force-complete marks run COMPLETED, fails open legs, tears down runtime")
    void forceCompleteTearsDownRuntime() {
        orchestrator.onForceCompleteRequested(
                new ForceCompleteRequestedEvent(runId, "Stuck run", "user@test.com"));

        assertThat(run.status()).isEqualTo(RunStatus.COMPLETED);
        assertThat(openLeg.status()).isEqualTo(LegStatus.FAILED);

        verify(scheduledTaskRepository).cancelByRunId(runId);
        verify(subscriptionRegistry).unregister(runId);
        assertThat(runCache.get(runId)).isEmpty();

        ArgumentCaptor<Run> runCaptor = ArgumentCaptor.forClass(Run.class);
        verify(runRepository).save(runCaptor.capture());
        assertThat(runCaptor.getValue().status()).isEqualTo(RunStatus.COMPLETED);
        verify(legRepository).save(openLeg);
    }

    @Test
    @DisplayName("force-complete from cached MANUAL_INTERVENTION_REQUIRED run tears down runtime")
    void forceCompleteFromManualInterventionTearsDownRuntime() throws Exception {
        Run stuckRun = Run.createScheduled(
                "PHASE_SPREAD", "SENSEX", LocalDate.of(2026, 6, 12),
                Money.of("10000"), 1, 20,
                UUID.randomUUID(), PhaseSpreadConfigDefaults.platformDefault(),
                "test-user");
        stuckRun.transitionTo(RunStatus.ENTRY_IN_PROGRESS, "SCHEDULER", "entry started");
        stuckRun.recordEntryFailure("strike selection failed");
        stuckRun.transitionTo(RunStatus.MANUAL_INTERVENTION_REQUIRED, "SCHEDULER", "strike selection failed");
        UUID stuckId = stuckRun.id();
        runCache.put(stuckRun, List.of(), List.of());
        injectSyncExecutor(stuckId);

        orchestrator.onForceCompleteRequested(
                new ForceCompleteRequestedEvent(stuckId, "User cleanup", "user@test.com"));

        assertThat(stuckRun.status()).isEqualTo(RunStatus.COMPLETED);
        assertThat(runCache.get(stuckId)).isEmpty();
        verify(scheduledTaskRepository).cancelByRunId(stuckId);
        verify(subscriptionRegistry).unregister(stuckId);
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
