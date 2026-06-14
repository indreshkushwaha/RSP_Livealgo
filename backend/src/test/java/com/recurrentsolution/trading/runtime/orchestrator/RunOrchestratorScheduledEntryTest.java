package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.application.port.*;
import com.recurrentsolution.trading.application.service.BrokerOrderUpdateResolver;
import com.recurrentsolution.trading.domain.common.BrokerName;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.leg.LegStatus;
import com.recurrentsolution.trading.domain.leg.OptionType;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.order.OrderType;
import com.recurrentsolution.trading.domain.order.ProductType;
import com.recurrentsolution.trading.domain.pair.PairRole;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.audit.AuditEvent;
import com.recurrentsolution.trading.domain.scheduler.TaskType;
import com.recurrentsolution.trading.domain.session.BrokerSession;
import com.recurrentsolution.trading.domain.strategy.SpreadLegSelection;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfigDefaults;
import com.recurrentsolution.trading.shared.exception.InvalidRequestException;
import com.recurrentsolution.trading.runtime.event.OrderUpdateEvent;
import com.recurrentsolution.trading.runtime.event.ScheduledTaskFiredEvent;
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
import java.lang.reflect.Method;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RunOrchestrator scheduled entry")
class RunOrchestratorScheduledEntryTest {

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
    private UUID sessionId;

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

        LocalDate expiry = LocalDate.of(2026, 6, 12);
        run = Run.createScheduled(
                "PHASE_SPREAD", "SENSEX", expiry,
                Money.of("10000"), 1, 20,
                UUID.randomUUID(), PhaseSpreadConfigDefaults.platformDefault(),
                "test-user"
        );
        runId = run.id();
        sessionId = UUID.randomUUID();

        injectSyncExecutor(runId);
    }

    @Test
    @DisplayName("scheduled ENTRY resolves strikes, persists pairs/legs, places NRML orders, stays ENTRY_IN_PROGRESS")
    void scheduledEntryPlacesOrders() {
        SpreadLegSelection selection = buildSelection(run.expiryDate());
        when(runRepository.findById(runId)).thenReturn(Optional.of(run));
        when(sessionRepository.findActiveSession()).thenReturn(Optional.of(
                BrokerSession.reconstitute(sessionId, "user", BrokerName.ZERODHA,
                        "key", "token", null, "ZE1", "user", true,
                        Instant.now().plusSeconds(3600), Instant.now(), Instant.now())
        ));
        when(instrumentMasterService.loadSensexOptions(run.expiryDate())).thenReturn(List.of());
        when(strikeSelectionService.selectSpread(any(), anyList())).thenReturn(selection);
        when(runRepository.save(any(Run.class))).thenAnswer(inv -> {
            Run saved = inv.getArgument(0);
            saved.acknowledgePersistedVersion(saved.version() + 1);
            return saved;
        });
        when(legRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
        when(optionPairRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
        when(orderRepository.save(any(BrokerOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(brokerClient.placeOrder(any())).thenReturn("broker-order-1");

        UUID taskId = UUID.randomUUID();
        orchestrator.onScheduledTaskFired(new ScheduledTaskFiredEvent(
                taskId, runId, TaskType.ENTRY, Instant.now()));

        assertThat(run.status()).isEqualTo(RunStatus.ENTRY_IN_PROGRESS);
        verify(runRepository, times(1)).save(any(Run.class));
        verify(optionPairRepository).saveAll(argThat(pairs -> pairs.size() == 2));
        verify(legRepository).saveAll(argThat(legs -> legs.size() == 4));
        verify(brokerClient, times(1)).placeOrder(any());
        verify(scheduledTaskRepository).markFired(eq(taskId), any(Instant.class));
        verify(subscriptionRegistry, never()).register(eq(runId), anySet());
    }

    @Test
    @DisplayName("transitions to ACTIVE and subscribes all legs after all four entry fills")
    void activeAfterAllEntryFills() throws Exception {
        run.transitionTo(RunStatus.ENTRY_IN_PROGRESS, "SCHEDULER", "test");
        EnterSpreadEntryPlanner.Plan plan = enterSpreadEntryPlanner.plan(run, buildSelection(run.expiryDate()));
        List<Leg> legs = new ArrayList<>(plan.legs());
        runCache.put(run, legs, plan.pairs());

        List<BrokerOrder> orders = new ArrayList<>();
        for (Leg leg : legs) {
            BrokerOrder order = BrokerOrder.createPendingPlacement(
                    runId, leg.id(), leg.instrument(), OrderType.MARKET, ProductType.NRML,
                    leg.isBuy() ? com.recurrentsolution.trading.domain.common.TransactionSide.BUY
                            : com.recurrentsolution.trading.domain.common.TransactionSide.SELL,
                    leg.quantity(), null, true, false);
            order.recordPlaced("broker-" + leg.id(), Instant.now());
            leg.recordEntryOrderPlaced(order.id());
            orders.add(order);
        }

        when(orderRepository.findById(any())).thenAnswer(inv -> {
            UUID id = inv.getArgument(0);
            return orders.stream().filter(o -> o.id().equals(id)).findFirst();
        });
        when(runRepository.save(any(Run.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderRepository.save(any(BrokerOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(legRepository.findByRunIdOrderByLegNumber(runId)).thenAnswer(inv -> legs);
        when(optionPairRepository.findByRunId(runId)).thenAnswer(inv -> plan.pairs());
        when(optionPairRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
        when(legRepository.save(any(Leg.class))).thenAnswer(inv -> inv.getArgument(0));

        Method processOrderUpdate = RunOrchestrator.class.getDeclaredMethod(
                "processOrderUpdate", OrderUpdateEvent.class, UUID.class);
        processOrderUpdate.setAccessible(true);

        for (int i = 0; i < 3; i++) {
            Leg leg = legs.get(i);
            BrokerOrder order = orders.get(i);
            processOrderUpdate.invoke(orchestrator, fillEvent(order), order.id());
            assertThat(run.status()).isEqualTo(RunStatus.ENTRY_IN_PROGRESS);
        }

        BrokerOrder lastOrder = orders.get(3);
        processOrderUpdate.invoke(orchestrator, fillEvent(lastOrder), lastOrder.id());

        assertThat(run.status()).isEqualTo(RunStatus.ACTIVE);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Set<Instrument>> captor = ArgumentCaptor.forClass(Set.class);
        verify(subscriptionRegistry).register(eq(runId), captor.capture());
        Set<Instrument> subscribed = captor.getValue();
        assertThat(subscribed).hasSize(4);
        assertThat(legs.stream().map(Leg::instrument).allMatch(subscribed::contains)).isTrue();
    }

    @Test
    @DisplayName("strike selection failure → COMPLETED, failureReason, runtime torn down")
    void scheduledEntryStrikeFailure() {
        runCache.put(run, List.of(), List.of());
        when(runRepository.findById(runId)).thenReturn(Optional.of(run));
        when(sessionRepository.findActiveSession()).thenReturn(Optional.of(
                BrokerSession.reconstitute(sessionId, "user", BrokerName.ZERODHA,
                        "key", "token", null, "ZE1", "user", true,
                        Instant.now().plusSeconds(3600), Instant.now(), Instant.now())
        ));
        when(instrumentMasterService.loadSensexOptions(run.expiryDate())).thenReturn(List.of());
        when(strikeSelectionService.selectSpread(any(), anyList()))
                .thenThrow(new InvalidRequestException("shortCe", "no CE strike within premium tolerance of 50"));
        when(runRepository.save(any(Run.class))).thenAnswer(inv -> {
            Run saved = inv.getArgument(0);
            saved.acknowledgePersistedVersion(saved.version() + 1);
            return saved;
        });

        UUID taskId = UUID.randomUUID();
        orchestrator.onScheduledTaskFired(new ScheduledTaskFiredEvent(
                taskId, runId, TaskType.ENTRY, Instant.now()));

        assertThat(run.status()).isEqualTo(RunStatus.COMPLETED);
        assertThat(run.failureReason()).contains("₹50");
        assertThat(run.recoveryAttempts()).isZero();
        assertThat(runCache.get(runId)).isEmpty();
        verify(brokerClient, never()).placeOrder(any());
        verify(legRepository, never()).saveAll(anyList());
        verify(scheduledTaskRepository).markFired(eq(taskId), any(Instant.class));
        verify(scheduledTaskRepository).cancelByRunId(runId);
        verify(subscriptionRegistry).unregister(runId);
        verify(auditRepository).save(argThat((AuditEvent e) ->
                "SCHEDULED_ENTRY_FAILED".equals(e.eventType())));
    }

    @Test
    @DisplayName("scheduled EXIT on COMPLETED run marks task fired and tears down runtime")
    void exitTaskOnCompletedRunMarksFired() {
        run.forceComplete(Instant.now(), "test", "done");
        runCache.put(run, List.of(), List.of());
        when(runRepository.findById(runId)).thenReturn(Optional.of(run));

        UUID taskId = UUID.randomUUID();
        orchestrator.onScheduledTaskFired(new ScheduledTaskFiredEvent(
                taskId, runId, TaskType.EXIT, Instant.now()));

        verify(scheduledTaskRepository).markFired(eq(taskId), any(Instant.class));
        verify(scheduledTaskRepository).cancelByRunId(runId);
        assertThat(runCache.get(runId)).isEmpty();
        verify(runRepository, never()).save(any());
    }

    @Test
    @DisplayName("scheduled EXIT on SCHEDULED run marks task fired without square-off")
    void exitIgnoredWhenNotActive() {
        when(runRepository.findById(runId)).thenReturn(Optional.of(run));

        UUID taskId = UUID.randomUUID();
        orchestrator.onScheduledTaskFired(new ScheduledTaskFiredEvent(
                taskId, runId, TaskType.EXIT, Instant.now()));

        verify(scheduledTaskRepository).markFired(eq(taskId), any(Instant.class));
        verify(runRepository, never()).save(any());
    }

    private OrderUpdateEvent fillEvent(BrokerOrder order) {
        return new OrderUpdateEvent(
                order.brokerOrderId(), "COMPLETE", order.quantity(), "50.00",
                null, order.instrument().tradingSymbol(), Instant.now(), null
        );
    }

    private SpreadLegSelection buildSelection(LocalDate expiry) {
        return new SpreadLegSelection(
                resolved(79001, "SENSEX2560979000CE", 79000, OptionType.CE, false),
                resolved(79301, "SENSEX2560979300CE", 79300, OptionType.CE, true),
                resolved(79002, "SENSEX2560979000PE", 79000, OptionType.PE, false),
                resolved(78702, "SENSEX2560978700PE", 78700, OptionType.PE, true)
        );
    }

    private SpreadLegSelection.ResolvedLeg resolved(
            long token, String symbol, int strike, OptionType type, boolean isBuy) {
        return new SpreadLegSelection.ResolvedLeg(
                Instrument.of(token, symbol, "BFO"),
                Money.of(strike),
                type,
                isBuy
        );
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
