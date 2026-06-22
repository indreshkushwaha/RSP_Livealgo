package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.application.port.*;
import com.recurrentsolution.trading.application.service.BrokerOrderUpdateResolver;
import com.recurrentsolution.trading.application.service.BrokerStateSnapshotBuilder;
import com.recurrentsolution.trading.application.service.RecoveryPlanner;
import com.recurrentsolution.trading.application.service.ReconciliationService;
import com.recurrentsolution.trading.application.service.RunAggregateSnapshotBuilder;
import com.recurrentsolution.trading.application.service.RunPersistenceService;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.order.BrokerOrderStatus;
import com.recurrentsolution.trading.domain.order.OrderType;
import com.recurrentsolution.trading.domain.order.ProductType;
import com.recurrentsolution.trading.domain.common.TransactionSide;
import com.recurrentsolution.trading.domain.reconciliation.ReconciliationTrigger;
import com.recurrentsolution.trading.domain.reconciliation.RunAggregateSnapshot;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfigDefaults;
import com.recurrentsolution.trading.runtime.event.ReconciliationRequestedEvent;
import com.recurrentsolution.trading.runtime.event.SessionActivatedEvent;
import com.recurrentsolution.trading.runtime.market.InstrumentMasterService;
import com.recurrentsolution.trading.runtime.market.QuoteCache;
import com.recurrentsolution.trading.runtime.registry.TokenSubscriptionRegistry;
import com.recurrentsolution.trading.runtime.reconciliation.RunReconciliationCache;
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
import java.util.concurrent.AbstractExecutorService;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RunOrchestrator reconciliation")
class RunOrchestratorReconciliationTest {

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
    @Mock private RunAggregateSnapshotBuilder aggregateSnapshotBuilder;
    @Mock private ApplicationEventPublisher applicationEventPublisher;

    private RunCache runCache;
    private RunOrchestrator orchestrator;
    private UUID runId;
    private Run run;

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
                aggregateSnapshotBuilder,
                new BrokerStateSnapshotBuilder(brokerClient),
                new ReconciliationTimestampHolder(),
                new RunReconciliationCache(),
                runPersistenceService);

        runId = UUID.randomUUID();
        run = Run.reconstitute(
                runId, "SHORT_STRADDLE", "SENSEX", LocalDate.of(2026, 6, 12),
                Money.of("10000"), 1, 20,
                RunStatus.ACTIVE,
                Money.ZERO, Money.ZERO, Money.ZERO,
                Instant.now(), null, Money.ZERO, null,
                null, null, 0,
                1L, Instant.now(), Instant.now(), "test-user",
                UUID.randomUUID(), PhaseSpreadConfigDefaults.platformDefault());

        injectSyncExecutor(runId);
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

    @Test
    @DisplayName("placement timeout recovery imports order by client tag")
    void placementTimeoutRecovery() throws Exception {
        UUID orderId = UUID.randomUUID();
        String clientTag = orderId.toString().replace("-", "").substring(0, 20);
        Instrument ce = Instrument.of(100L, "SENSEX2661175400CE", "BFO");

        BrokerOrder order = BrokerOrder.reconstitute(
                orderId, runId, UUID.randomUUID(), null,
                ce, OrderType.MARKET, ProductType.NRML, TransactionSide.SELL,
                20, null, true, false,
                0, 20, 0, Money.ZERO,
                BrokerOrderStatus.PLACEMENT_FAILED, "timeout",
                null, null, null,
                Instant.now(), Instant.now());

        when(runRepository.findById(runId)).thenReturn(Optional.of(run));
        when(aggregateSnapshotBuilder.build(run)).thenReturn(
                new com.recurrentsolution.trading.domain.reconciliation.RunAggregateSnapshot(
                        run, null, List.of(), List.of(order)));
        when(brokerClient.fetchPositions()).thenReturn(List.of());
        when(brokerClient.fetchOrdersForInstruments(any())).thenReturn(List.of());
        when(brokerClient.fetchOrderByTag(clientTag)).thenReturn(Optional.of(
                new BrokerClient.OrderStatusResponse(
                        "broker-timeout", "OPEN", 0, Money.ZERO, null, clientTag, ce, false)));
        when(orderRepository.findByRunIdOrderByCreatedAt(runId)).thenReturn(List.of(order));
        when(legRepository.findByRunIdOrderByLegNumber(runId)).thenReturn(List.of());
        when(optionPairRepository.findByRunId(runId)).thenReturn(List.of());
        when(runRepository.save(any(Run.class))).thenAnswer(inv -> inv.getArgument(0));

        orchestrator.onReconciliationRequested(
                new ReconciliationRequestedEvent(runId, ReconciliationTrigger.POST_EXECUTION));

        verify(orderRepository, atLeastOnce()).save(any(BrokerOrder.class));
    }

    @Test
    @DisplayName("POST_EXECUTION reconciliation skipped within placement grace window")
    void postExecutionGraceSkipsReconciliation() throws Exception {
        Field placementField = RunOrchestrator.class.getDeclaredField("lastOrderPlacementAt");
        placementField.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<UUID, Instant> placementTimes =
                (Map<UUID, Instant>) placementField.get(orchestrator);
        placementTimes.put(runId, Instant.now());

        orchestrator.onReconciliationRequested(
                new ReconciliationRequestedEvent(runId, ReconciliationTrigger.POST_EXECUTION));

        verify(runRepository, never()).findById(runId);
        verify(brokerClient, never()).fetchPositions();
    }

    @Test
    @DisplayName("duplicate reconciliation events coalesce while in-flight")
    void duplicateReconciliationCoalesced() throws Exception {
        Field inFlightField = RunOrchestrator.class.getDeclaredField("reconciliationInFlight");
        inFlightField.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<UUID, java.util.concurrent.atomic.AtomicBoolean> inFlightMap =
                (Map<UUID, java.util.concurrent.atomic.AtomicBoolean>) inFlightField.get(orchestrator);
        inFlightMap.put(runId, new java.util.concurrent.atomic.AtomicBoolean(true));

        orchestrator.onReconciliationRequested(
                new ReconciliationRequestedEvent(runId, ReconciliationTrigger.PERIODIC));
        orchestrator.onReconciliationRequested(
                new ReconciliationRequestedEvent(runId, ReconciliationTrigger.STARTUP));

        verify(runRepository, never()).findById(runId);
        verify(brokerClient, never()).fetchPositions();
    }

    @Test
    @DisplayName("transient PERIODIC mismatch is debounced — run freezes only after a second consecutive cycle")
    void periodicMismatchDebouncedBeforeFreeze() {
        UUID orderId = UUID.randomUUID();
        Instrument ce = Instrument.of(100L, "SENSEX2661175400CE", "BFO");
        BrokerOrder failed = BrokerOrder.reconstitute(
                orderId, runId, UUID.randomUUID(), null,
                ce, OrderType.MARKET, ProductType.NRML, TransactionSide.SELL,
                20, null, true, false,
                0, 20, 0, Money.ZERO,
                BrokerOrderStatus.PLACEMENT_FAILED, "timeout",
                null, null, null,
                Instant.now(), Instant.now());

        when(runRepository.findById(runId)).thenReturn(Optional.of(run));
        when(aggregateSnapshotBuilder.build(run)).thenReturn(
                new RunAggregateSnapshot(run, null, List.of(), List.of(failed)));
        when(brokerClient.fetchPositions()).thenReturn(List.of());
        when(brokerClient.fetchOrdersForInstruments(any())).thenReturn(List.of());
        when(runRepository.save(any(Run.class))).thenAnswer(inv -> inv.getArgument(0));

        // First periodic cycle: tentative drift — the healthy run must NOT be frozen.
        orchestrator.onReconciliationRequested(
                new ReconciliationRequestedEvent(runId, ReconciliationTrigger.PERIODIC));
        assertEquals(RunStatus.ACTIVE, run.status());

        // Second consecutive mismatch confirms the drift — now freeze.
        orchestrator.onReconciliationRequested(
                new ReconciliationRequestedEvent(runId, ReconciliationTrigger.PERIODIC));
        assertEquals(RunStatus.RECOVERY_PENDING, run.status());
    }

    @Test
    @DisplayName("session activation re-subscribes and requests reconciliation for cached live runs")
    void sessionActivationResumesCachedRuns() {
        runCache.put(run, List.of(), List.of());

        orchestrator.onSessionActivated(new SessionActivatedEvent(
                "user", "access-token", "api-key", "ZE1234", Instant.now()));

        verify(applicationEventPublisher, atLeastOnce())
                .publishEvent(any(ReconciliationRequestedEvent.class));
    }
}
