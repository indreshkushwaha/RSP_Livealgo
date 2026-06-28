package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.application.port.*;
import com.recurrentsolution.trading.application.service.BrokerOrderUpdateResolver;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.leg.LegStatus;
import com.recurrentsolution.trading.domain.leg.OptionType;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.pair.OptionPair;
import com.recurrentsolution.trading.domain.pair.PairStatus;
import com.recurrentsolution.trading.domain.pair.PairType;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.strategy.PairLegSelection;
import com.recurrentsolution.trading.domain.strategy.RollPairAction;
import com.recurrentsolution.trading.domain.strategy.SpreadLegSelection;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfigDefaults;
import com.recurrentsolution.trading.runtime.event.OrderUpdateEvent;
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
@DisplayName("RunOrchestrator roll pair")
class RunOrchestratorRollPairTest {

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
    private List<OptionPair> pairs;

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

        runId = UUID.randomUUID();
        run = Run.reconstitute(
                runId, "PHASE_SPREAD", "SENSEX", LocalDate.of(2026, 6, 12),
                Money.of("10000"), 1, 20,
                RunStatus.ACTIVE,
                Money.ZERO, Money.ZERO, Money.ZERO,
                Instant.now(), null, Money.ZERO, null,
                null, null, 0,
                1L, Instant.now(), Instant.now(), "test-user",
                UUID.randomUUID(), PhaseSpreadConfigDefaults.platformDefault()
        );
        injectSyncExecutor(runId);
    }

    @Test
    @DisplayName("PE roll (CE trigger) increments ce_phase only after new legs fill")
    void rollPePairIncrementsCePhaseAfterFills() throws Exception {
        OptionPair cePair = setupActiveEntry();
        OptionPair pePair = pairs.stream().filter(p -> p.pairType() == PairType.PE).findFirst().orElseThrow();

        when(strikeSelectionService.selectPePair(any(), any())).thenReturn(buildRollPeSelection());

        executeRollThroughFills(PairType.PE, OptionType.PE, 79101L);

        assertThat(cePair.phase()).isEqualTo(1);
        assertThat(pePair.phase()).isZero();
    }

    @Test
    @DisplayName("CE roll (PE trigger) increments pe_phase only after new legs fill")
    void rollCePairIncrementsPePhaseAfterFills() throws Exception {
        setupActiveEntry();
        OptionPair cePair = pairs.stream().filter(p -> p.pairType() == PairType.CE).findFirst().orElseThrow();
        OptionPair pePair = pairs.stream().filter(p -> p.pairType() == PairType.PE).findFirst().orElseThrow();

        when(strikeSelectionService.selectCePair(any(), any())).thenReturn(buildRollCeSelection());

        executeRollThroughFills(PairType.CE, OptionType.CE, 79201L);

        assertThat(pePair.phase()).isEqualTo(1);
        assertThat(cePair.phase()).isZero();
    }

    @Test
    @DisplayName("PE roll skips broker orders when selection matches current pair")
    void rollPePairSkipsBrokerWhenSelectionMatchesCurrentPair() throws Exception {
        OptionPair cePair = setupActiveEntry();
        OptionPair pePair = pairs.stream().filter(p -> p.pairType() == PairType.PE).findFirst().orElseThrow();

        when(strikeSelectionService.selectPePair(any(), any())).thenReturn(buildSamePeSelectionAsHeld());
        when(instrumentMasterService.loadSensexOptions(any())).thenReturn(List.of());
        when(optionPairRepository.findByRunId(runId)).thenReturn(pairs);
        when(legRepository.findByRunIdOrderByLegNumber(runId))
                .thenReturn(runCache.get(runId).orElseThrow().legs());
        when(optionPairRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        invokeHandleRollPair(PairType.PE);

        verify(brokerClient, never()).placeOrder(any());
        verify(orderRepository, never()).save(any());
        assertThat(cePair.phase()).isEqualTo(1);
        assertThat(pePair.phase()).isZero();
    }

    @Test
    @DisplayName("CE roll skips broker orders when selection matches current pair")
    void rollCePairSkipsBrokerWhenSelectionMatchesCurrentPair() throws Exception {
        setupActiveEntry();
        OptionPair cePair = pairs.stream().filter(p -> p.pairType() == PairType.CE).findFirst().orElseThrow();
        OptionPair pePair = pairs.stream().filter(p -> p.pairType() == PairType.PE).findFirst().orElseThrow();

        when(strikeSelectionService.selectCePair(any(), any())).thenReturn(buildSameCeSelectionAsHeld());
        when(instrumentMasterService.loadSensexOptions(any())).thenReturn(List.of());
        when(optionPairRepository.findByRunId(runId)).thenReturn(pairs);
        when(legRepository.findByRunIdOrderByLegNumber(runId))
                .thenReturn(runCache.get(runId).orElseThrow().legs());
        when(optionPairRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        invokeHandleRollPair(PairType.CE);

        verify(brokerClient, never()).placeOrder(any());
        verify(orderRepository, never()).save(any());
        assertThat(pePair.phase()).isEqualTo(1);
        assertThat(cePair.phase()).isZero();
    }

    private void invokeHandleRollPair(PairType rollPairType) throws Exception {
        Method handleRollPair = RunOrchestrator.class.getDeclaredMethod(
                "handleRollPair", RunCache.RunSnapshot.class, RollPairAction.class);
        handleRollPair.setAccessible(true);
        RunCache.RunSnapshot snapshot = runCache.get(runId).orElseThrow();
        handleRollPair.invoke(orchestrator, snapshot, new RollPairAction(rollPairType));
    }

    private OptionPair setupActiveEntry() {
        SpreadLegSelection selection = buildInitialSelection();
        EnterSpreadEntryPlanner.Plan entryPlan = enterSpreadEntryPlanner.plan(run, selection);
        List<Leg> legs = new ArrayList<>(entryPlan.legs());
        for (Leg leg : legs) {
            leg.recordEntryOrderPlaced(UUID.randomUUID());
            leg.recordEntryFilled(Money.of("50"), Instant.now());
        }
        pairs = new ArrayList<>(entryPlan.pairs());
        for (OptionPair p : pairs) p.transitionTo(PairStatus.ACTIVE);
        runCache.put(run, legs, pairs);
        return pairs.stream().filter(p -> p.pairType() == PairType.CE).findFirst().orElseThrow();
    }

    private void executeRollThroughFills(PairType rollPairType, OptionType legType, long newShortToken)
            throws Exception {
        Method handleRollPair = RunOrchestrator.class.getDeclaredMethod(
                "handleRollPair", RunCache.RunSnapshot.class, RollPairAction.class);
        handleRollPair.setAccessible(true);
        Method processOrderUpdate = RunOrchestrator.class.getDeclaredMethod(
                "processOrderUpdate", OrderUpdateEvent.class, UUID.class);
        processOrderUpdate.setAccessible(true);

        Map<UUID, BrokerOrder> savedOrders = new HashMap<>();
        when(brokerClient.placeOrder(any())).thenReturn("broker-order");
        when(orderRepository.save(any())).thenAnswer(inv -> {
            BrokerOrder o = inv.getArgument(0);
            savedOrders.put(o.id(), o);
            return o;
        });
        when(optionPairRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(legRepository.save(any(Leg.class))).thenAnswer(inv -> inv.getArgument(0));
        when(legRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(runRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(instrumentMasterService.loadSensexOptions(any())).thenReturn(List.of());

        RunCache.RunSnapshot snapshot = runCache.get(runId).orElseThrow();
        handleRollPair.invoke(orchestrator, snapshot, new RollPairAction(rollPairType));

        when(orderRepository.findById(any())).thenAnswer(inv -> Optional.ofNullable(savedOrders.get(inv.getArgument(0))));

        List<BrokerOrder> exitOrders = savedOrders.values().stream()
                .filter(BrokerOrder::isExitOrder)
                .filter(o -> snapshot.legs().stream()
                        .anyMatch(l -> l.id().equals(o.legId()) && l.optionType() == legType))
                .toList();
        assertThat(exitOrders).hasSize(1);

        BrokerOrder shortExit = exitOrders.get(0);
        when(legRepository.findByRunIdOrderByLegNumber(runId))
                .thenReturn(runCache.get(runId).orElseThrow().legs());
        when(optionPairRepository.findByRunId(runId)).thenReturn(pairs);
        processOrderUpdate.invoke(orchestrator, fillEvent(shortExit), shortExit.id());

        exitOrders = savedOrders.values().stream()
                .filter(BrokerOrder::isExitOrder)
                .filter(o -> runCache.get(runId).orElseThrow().legs().stream()
                        .anyMatch(l -> l.id().equals(o.legId()) && l.optionType() == legType))
                .toList();
        assertThat(exitOrders).hasSize(2);

        BrokerOrder longExit = exitOrders.stream()
                .filter(o -> !o.id().equals(shortExit.id()))
                .findFirst().orElseThrow();
        when(legRepository.findByRunIdOrderByLegNumber(runId))
                .thenReturn(runCache.get(runId).orElseThrow().legs());
        processOrderUpdate.invoke(orchestrator, fillEvent(longExit), longExit.id());

        List<BrokerOrder> entryOrders = placedEntryOrdersForType(savedOrders, legType);
        assertThat(entryOrders).hasSize(1);

        BrokerOrder longEntry = entryOrders.get(0);
        when(legRepository.findByRunIdOrderByLegNumber(runId))
                .thenReturn(runCache.get(runId).orElseThrow().legs());
        processOrderUpdate.invoke(orchestrator, fillEvent(longEntry), longEntry.id());

        entryOrders = placedEntryOrdersForType(savedOrders, legType);
        assertThat(entryOrders).hasSize(2);

        BrokerOrder shortEntry = entryOrders.stream()
                .filter(o -> !o.id().equals(longEntry.id()))
                .findFirst().orElseThrow();
        when(legRepository.findByRunIdOrderByLegNumber(runId))
                .thenReturn(runCache.get(runId).orElseThrow().legs());
        processOrderUpdate.invoke(orchestrator, fillEvent(shortEntry), shortEntry.id());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Set<Instrument>> captor = ArgumentCaptor.forClass(Set.class);
        verify(subscriptionRegistry, atLeastOnce()).register(eq(runId), captor.capture());
        Set<Instrument> lastSubscription = captor.getAllValues().get(captor.getAllValues().size() - 1);
        assertThat(lastSubscription).hasSize(4);
        assertThat(lastSubscription.stream().anyMatch(i -> i.token() == newShortToken)).isTrue();
    }

    private List<BrokerOrder> placedEntryOrdersForType(Map<UUID, BrokerOrder> savedOrders, OptionType legType) {
        return savedOrders.values().stream()
                .filter(BrokerOrder::isEntryOrder)
                .filter(o -> o.brokerOrderId() != null)
                .filter(o -> runCache.get(runId).orElseThrow().legs().stream()
                        .anyMatch(l -> l.id().equals(o.legId()) && l.optionType() == legType))
                .toList();
    }

    private OrderUpdateEvent fillEvent(BrokerOrder order) {
        return new OrderUpdateEvent(
                order.brokerOrderId(), "COMPLETE", order.quantity(), "55.00",
                null, order.instrument().tradingSymbol(), Instant.now(), null
        );
    }

    private SpreadLegSelection buildInitialSelection() {
        return new SpreadLegSelection(
                resolved(79001, "SENSEX2560979000CE", 79000, OptionType.CE, false),
                resolved(79301, "SENSEX2560979300CE", 79300, OptionType.CE, true),
                resolved(79002, "SENSEX2560979000PE", 79000, OptionType.PE, false),
                resolved(78702, "SENSEX2560978700PE", 78700, OptionType.PE, true)
        );
    }

    private PairLegSelection buildRollCeSelection() {
        return new PairLegSelection(
                resolved(79201, "SENSEX2560979200CE", 79200, OptionType.CE, false),
                resolved(79501, "SENSEX2560979500CE", 79500, OptionType.CE, true)
        );
    }

    private PairLegSelection buildRollPeSelection() {
        return new PairLegSelection(
                resolved(79101, "SENSEX2560979100PE", 79100, OptionType.PE, false),
                resolved(78801, "SENSEX2560978800PE", 78800, OptionType.PE, true)
        );
    }

    private PairLegSelection buildSamePeSelectionAsHeld() {
        return new PairLegSelection(
                resolved(79002, "SENSEX2560979000PE", 79000, OptionType.PE, false),
                resolved(78702, "SENSEX2560978700PE", 78700, OptionType.PE, true)
        );
    }

    private PairLegSelection buildSameCeSelectionAsHeld() {
        return new PairLegSelection(
                resolved(79001, "SENSEX2560979000CE", 79000, OptionType.CE, false),
                resolved(79301, "SENSEX2560979300CE", 79300, OptionType.CE, true)
        );
    }

    private SpreadLegSelection.ResolvedLeg resolved(
            long token, String symbol, int strike, OptionType type, boolean isBuy) {
        return new SpreadLegSelection.ResolvedLeg(
                Instrument.of(token, symbol, "BFO"), Money.of(strike), type, isBuy);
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
