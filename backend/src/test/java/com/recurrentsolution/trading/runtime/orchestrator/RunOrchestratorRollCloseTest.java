package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.application.port.*;
import com.recurrentsolution.trading.application.service.BrokerOrderUpdateResolver;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.leg.LegStatus;
import com.recurrentsolution.trading.domain.leg.OptionType;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.order.OrderType;
import com.recurrentsolution.trading.domain.order.ProductType;
import com.recurrentsolution.trading.domain.pair.OptionPair;
import com.recurrentsolution.trading.domain.pair.PairRole;
import com.recurrentsolution.trading.domain.pair.PairStatus;
import com.recurrentsolution.trading.domain.pair.PairType;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.strategy.ClosePairAction;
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
@DisplayName("RunOrchestrator roll and close")
class RunOrchestratorRollCloseTest {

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
    @DisplayName("final close PE pair unsubscribes SHORT_PE and marks pair FINAL_CLOSED")
    void closePePair() throws Exception {
        SpreadLegSelection selection = buildSelection();
        EnterSpreadEntryPlanner.Plan entryPlan = enterSpreadEntryPlanner.plan(run, selection);
        List<Leg> legs = new ArrayList<>(entryPlan.legs());
        for (Leg leg : legs) {
            leg.recordEntryOrderPlaced(UUID.randomUUID());
            leg.recordEntryFilled(Money.of("50"), Instant.now());
        }
        List<OptionPair> pairs = new ArrayList<>(entryPlan.pairs());
        for (OptionPair p : pairs) p.transitionTo(PairStatus.ACTIVE);

        runCache.put(run, legs, pairs);

        Method handleClosePair = RunOrchestrator.class.getDeclaredMethod(
                "handleClosePair", RunCache.RunSnapshot.class, ClosePairAction.class);
        handleClosePair.setAccessible(true);
        Method processOrderUpdate = RunOrchestrator.class.getDeclaredMethod(
                "processOrderUpdate", OrderUpdateEvent.class, UUID.class);
        processOrderUpdate.setAccessible(true);

        Map<UUID, BrokerOrder> savedOrders = new HashMap<>();
        when(brokerClient.placeOrder(any())).thenReturn("broker-exit");
        when(orderRepository.save(any())).thenAnswer(inv -> {
            BrokerOrder o = inv.getArgument(0);
            savedOrders.put(o.id(), o);
            return o;
        });
        when(optionPairRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(legRepository.save(any(Leg.class))).thenAnswer(inv -> inv.getArgument(0));
        when(runRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        RunCache.RunSnapshot snapshot = runCache.get(runId).orElseThrow();
        handleClosePair.invoke(orchestrator, snapshot, new ClosePairAction(PairType.PE, "final trigger"));

        OptionPair pePair = pairs.stream().filter(p -> p.pairType() == PairType.PE).findFirst().orElseThrow();

        when(orderRepository.findById(any())).thenAnswer(inv -> Optional.ofNullable(savedOrders.get(inv.getArgument(0))));
        when(optionPairRepository.findByRunId(runId)).thenReturn(pairs);

        List<BrokerOrder> peExitOrders = savedOrders.values().stream()
                .filter(BrokerOrder::isExitOrder)
                .filter(o -> snapshot.legs().stream()
                        .anyMatch(l -> l.id().equals(o.legId()) && l.optionType() == OptionType.PE))
                .toList();
        assertThat(peExitOrders).hasSize(1);

        BrokerOrder shortExit = peExitOrders.get(0);
        when(legRepository.findByRunIdOrderByLegNumber(runId))
                .thenReturn(runCache.get(runId).orElseThrow().legs());
        processOrderUpdate.invoke(orchestrator, exitEvent(shortExit), shortExit.id());

        peExitOrders = savedOrders.values().stream()
                .filter(BrokerOrder::isExitOrder)
                .filter(o -> runCache.get(runId).orElseThrow().legs().stream()
                        .anyMatch(l -> l.id().equals(o.legId()) && l.optionType() == OptionType.PE))
                .toList();
        assertThat(peExitOrders).hasSize(2);

        BrokerOrder longExit = peExitOrders.stream()
                .filter(o -> !o.id().equals(shortExit.id()))
                .findFirst().orElseThrow();
        when(legRepository.findByRunIdOrderByLegNumber(runId))
                .thenReturn(runCache.get(runId).orElseThrow().legs());
        processOrderUpdate.invoke(orchestrator, exitEvent(longExit), longExit.id());

        assertThat(pePair.status()).isEqualTo(PairStatus.FINAL_CLOSED);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Set<Instrument>> captor = ArgumentCaptor.forClass(Set.class);
        verify(subscriptionRegistry).register(eq(runId), captor.capture());
        Set<Instrument> remaining = captor.getValue();
        assertThat(remaining).hasSize(2);
        assertThat(remaining.stream().anyMatch(i -> i.tradingSymbol().contains("CE"))).isTrue();
    }

    private OrderUpdateEvent exitEvent(BrokerOrder order) {
        return new OrderUpdateEvent(
                order.brokerOrderId(), "COMPLETE", order.quantity(), "50.00",
                null, order.instrument().tradingSymbol(), Instant.now(), null
        );
    }

    private SpreadLegSelection buildSelection() {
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
