package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.application.port.*;
import com.recurrentsolution.trading.application.service.BrokerOrderUpdateResolver;
import com.recurrentsolution.trading.application.service.BrokerStateSnapshotBuilder;
import com.recurrentsolution.trading.application.service.OrderTransitionHelper;
import com.recurrentsolution.trading.application.service.OrderUpdateApplier;
import com.recurrentsolution.trading.application.service.RecoveryPlanner;
import com.recurrentsolution.trading.application.service.ReconciliationService;
import com.recurrentsolution.trading.application.service.RunAggregateSnapshotBuilder;
import com.recurrentsolution.trading.application.service.RunPersistenceService;
import com.recurrentsolution.trading.application.usecase.ForceCompleteRunUseCase.ForceCompleteRequestedEvent;
import com.recurrentsolution.trading.application.usecase.SquareOffRunUseCase.SquareOffRequestedEvent;
import com.recurrentsolution.trading.domain.audit.AuditEvent;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.common.Quote;
import com.recurrentsolution.trading.domain.common.TransactionSide;
import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.leg.LegStatus;
import com.recurrentsolution.trading.domain.pair.OptionPair;
import com.recurrentsolution.trading.domain.pair.PairRole;
import com.recurrentsolution.trading.domain.pair.PairStatus;
import com.recurrentsolution.trading.domain.pair.PairType;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.order.BrokerOrderStatus;
import com.recurrentsolution.trading.domain.order.OrderType;
import com.recurrentsolution.trading.domain.order.ProductType;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.reconciliation.*;
import com.recurrentsolution.trading.domain.strategy.*;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import com.recurrentsolution.trading.runtime.event.OrderUpdateEvent;
import com.recurrentsolution.trading.runtime.event.ReconciliationRequestedEvent;
import com.recurrentsolution.trading.runtime.event.RunCreatedEvent;
import com.recurrentsolution.trading.runtime.event.SessionActivatedEvent;
import com.recurrentsolution.trading.runtime.event.ScheduledTaskFiredEvent;
import com.recurrentsolution.trading.domain.order.ClientOrderTag;
import com.recurrentsolution.trading.runtime.reconciliation.RunReconciliationCache;
import com.recurrentsolution.trading.runtime.reconciliation.ReconciliationTimestampHolder;
import com.recurrentsolution.trading.runtime.market.InstrumentMasterService;
import com.recurrentsolution.trading.runtime.market.QuoteCache;
import com.recurrentsolution.trading.runtime.market.SensexOptionInstrument;
import com.recurrentsolution.trading.runtime.market.TickListener;
import com.recurrentsolution.trading.runtime.registry.TokenSubscriptionRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * RunOrchestrator — the Single Writer for all Run and Leg state.
 *
 * <h2>Single Writer Principle</h2>
 * Only this class mutates Run and Leg objects. No use case, REST controller,
 * or scheduler may call mutating methods on Run/Leg directly. All state changes
 * flow through here.
 *
 * <h2>Tick evaluation flow</h2>
 * <pre>
 * KiteWebSocketAdapter → TickDispatcher → RunOrchestrator.onTick(quote)
 *   → for each active run:
 *       1. Snapshot quotes from QuoteCache
 *       2. Update unrealised P&L
 *       3. Check max-loss breach
 *       4. strategy.evaluate(context, quotes)
 *       5. Dispatch StrategyAction (EnterSpread / SquareOff / Recovery / NoOp)
 * </pre>
 *
 * <h2>Threading model</h2>
 * Each run gets a dedicated single-threaded ExecutorService. This ensures that
 * tick evaluations for the same run are serialized (no concurrent modifications)
 * while different runs are processed in parallel.
 *
 * onTick() is called from the Kite WebSocket thread. It immediately submits work
 * to per-run executors and returns — it never blocks the WS callback thread.
 *
 * <h2>Transaction boundaries</h2>
 * Broker API calls must NOT be inside @Transactional. The pattern is:
 * 1. persist BrokerOrder as PENDING_PLACEMENT (inside tx)
 * 2. call brokerClient.placeOrder() (outside tx)
 * 3. persist recordPlaced / recordPlacementFailed (inside tx)
 *
 * <h2>Architecture note</h2>
 * Runtime layer — imports domain, application ports, and runtime market.
 * No imports from interfaces.rest or other runtime sub-packages (except events).
 */
@Component
public class RunOrchestrator implements TickListener {

    private static final Logger log = LoggerFactory.getLogger(RunOrchestrator.class);

    /** Statuses eligible for tick-driven evaluation. */
    private static final Set<RunStatus> EVALUABLE_STATUSES = Set.of(
        RunStatus.AWAITING_ENTRY, RunStatus.ACTIVE
    );

    private static final Duration POST_EXECUTION_RECONCILIATION_GRACE = Duration.ofSeconds(3);

    /**
     * Number of consecutive reconciliation cycles that must report a mismatch before a
     * healthy run is frozen into RECOVERY_PENDING. Debounces transient drift (broker/WS
     * fill-propagation lag, mid-roll states). Manual recovery and post-execution triggers
     * are not debounced — they act immediately.
     */
    private static final int MISMATCH_CONFIRMATIONS_BEFORE_RECOVERY = 2;

    // ── Dependencies ─────────────────────────────────────────────────────
    private final RunRepository         runRepository;
    private final LegRepository         legRepository;
    private final OptionPairRepository  optionPairRepository;
    private final BrokerOrderRepository orderRepository;
    private final BrokerSessionRepository sessionRepository;
    private final AuditEventRepository  auditRepository;
    private final RunStateRepository    runStateRepository;
    private final ScheduledTaskRepository scheduledTaskRepository;
    private final BrokerClient          brokerClient;
    private final QuoteCache            quoteCache;
    private final TokenSubscriptionRegistry subscriptionRegistry;
    private final StrategyRegistry      strategyRegistry;
    private final InstrumentMasterService instrumentMasterService;
    private final StrikeSelectionService strikeSelectionService;
    private final EnterSpreadEntryPlanner enterSpreadEntryPlanner;
    private final RollPairEntryPlanner rollPairEntryPlanner;
    private final PhaseSpreadContextFactory phaseSpreadContextFactory;
    private final BrokerOrderUpdateResolver orderUpdateResolver;
    private final ReconciliationService reconciliationService;
    private final RecoveryPlanner recoveryPlanner;
    private final RunAggregateSnapshotBuilder aggregateSnapshotBuilder;
    private final BrokerStateSnapshotBuilder brokerSnapshotBuilder;
    private final ReconciliationTimestampHolder reconciliationTimestampHolder;
    private final RunReconciliationCache reconciliationCache;
    private final RunPersistenceService runPersistenceService;

    /** In-memory run state — the heartbeat of the orchestrator. */
    private final RunCache runCache;

    /**
     * Per-run executors: one single-threaded executor per run ID.
     * Ensures serial execution for a given run, parallel across runs.
     */
    private final ConcurrentHashMap<UUID, ExecutorService> runExecutors = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<UUID, PendingRoll> pendingRolls = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, PendingEntry> pendingEntries = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, PendingPairClose> pendingPairCloses = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, PendingSquareOff> pendingSquareOffs = new ConcurrentHashMap<>();
    /** Runs halted after an unrecoverable evaluation error — prevents log spam on every tick. */
    private final Set<UUID> haltedRuns = ConcurrentHashMap.newKeySet();

    private final ConcurrentHashMap<UUID, EvalCoalescer> evalCoalescers = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, AtomicBoolean> reconciliationInFlight = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, ReconciliationTrigger> pendingReconciliationTriggers =
            new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, Instant> lastOrderPlacementAt = new ConcurrentHashMap<>();
    /**
     * Consecutive reconciliation cycles that reported a mismatch for a healthy run.
     * Used to debounce transient broker/WebSocket propagation lag (and mid-roll states)
     * so a single false-positive cycle does not freeze a healthy run.
     */
    private final ConcurrentHashMap<UUID, Integer> consecutiveMismatchCounts = new ConcurrentHashMap<>();

    private record EvalCoalescer(AtomicBoolean inProgress, AtomicBoolean pending) {}

    /**
     * Sub-stage within entry/exit sequences. In-memory only — lost on restart.
     */
    private enum PairLegStage {
        COVER_SHORT,
        COVER_LONG,
        OPEN_LONG,
        OPEN_SHORT
    }

    private enum RollStage { CLOSING, OPENING }

    private record PendingEntry(
            List<UUID> legIds,
            List<UUID> orderIds,
            int nextToPlace
    ) {}

    private record PendingRoll(
            PairType pairType,
            RollStage stage,
            PairLegStage legStage,
            UUID pairId,
            UUID oldShortLegId,
            UUID oldLongLegId,
            UUID newShortLegId,
            UUID newLongLegId,
            UUID newShortOrderId,
            Instrument oldShortInstrument
    ) {}

    private record PendingPairClose(
            PairType pairType,
            PairLegStage legStage
    ) {}

    private record PendingSquareOff(
            List<PairType> pairQueue,
            int pairIndex,
            PairLegStage legStage
    ) {}

    public RunOrchestrator(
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
            BrokerOrderUpdateResolver orderUpdateResolver,
            ReconciliationService reconciliationService,
            RecoveryPlanner recoveryPlanner,
            RunAggregateSnapshotBuilder aggregateSnapshotBuilder,
            BrokerStateSnapshotBuilder brokerSnapshotBuilder,
            ReconciliationTimestampHolder reconciliationTimestampHolder,
            RunReconciliationCache reconciliationCache,
            RunPersistenceService runPersistenceService) {
        this.runRepository        = runRepository;
        this.legRepository        = legRepository;
        this.optionPairRepository = optionPairRepository;
        this.orderRepository      = orderRepository;
        this.sessionRepository    = sessionRepository;
        this.auditRepository      = auditRepository;
        this.runStateRepository   = runStateRepository;
        this.scheduledTaskRepository = scheduledTaskRepository;
        this.brokerClient         = brokerClient;
        this.quoteCache           = quoteCache;
        this.subscriptionRegistry = subscriptionRegistry;
        this.strategyRegistry     = strategyRegistry;
        this.instrumentMasterService = instrumentMasterService;
        this.strikeSelectionService  = strikeSelectionService;
        this.enterSpreadEntryPlanner = enterSpreadEntryPlanner;
        this.rollPairEntryPlanner    = rollPairEntryPlanner;
        this.phaseSpreadContextFactory = phaseSpreadContextFactory;
        this.runCache             = runCache;
        this.orderUpdateResolver  = orderUpdateResolver;
        this.reconciliationService = reconciliationService;
        this.recoveryPlanner       = recoveryPlanner;
        this.aggregateSnapshotBuilder = aggregateSnapshotBuilder;
        this.brokerSnapshotBuilder    = brokerSnapshotBuilder;
        this.reconciliationTimestampHolder = reconciliationTimestampHolder;
        this.reconciliationCache = reconciliationCache;
        this.runPersistenceService = runPersistenceService;
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────

    @PostConstruct
    public void loadLiveRunsAtStartup() {
        List<Run> liveRuns = runRepository.findByStatusIn(RunStatus.liveStatuses());
        log.info("RunOrchestrator: loading {} live run(s) from database", liveRuns.size());
        for (Run run : liveRuns) {
            try {
                loadRunIntoCache(run);
            } catch (Exception e) {
                log.error("RunOrchestrator: failed to load runId={} — skipping: {}",
                        run.id(), e.getMessage(), e);
            }
        }
    }

    /**
     * Register tick subscriptions after the full context is ready.
     * Doing this in {@link PostConstruct} triggers a bean cycle because
     * {@link TokenSubscriptionRegistry} reaches {@code KiteWebSocketAdapter}
     * while {@code RunOrchestrator} is still initialising.
     */
    @EventListener(ApplicationReadyEvent.class)
    @Order(2)
    public void registerSubscriptionsForLoadedRuns() {
        for (RunCache.RunSnapshot snapshot : runCache.all()) {
            try {
                registerSubscriptions(snapshot.run(), snapshot.legs(), snapshot.pairs());
            } catch (Exception e) {
                log.error("RunOrchestrator: failed to subscribe runId={}: {}",
                        snapshot.run().id(), e.getMessage(), e);
            }
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    @Order(3)
    public void runStartupReconciliation() {
        log.info("RunOrchestrator: startup reconciliation for {} cached run(s)", runCache.size());
        for (RunCache.RunSnapshot snapshot : runCache.all()) {
            reconciliationService.requestReconciliation(
                    snapshot.run().id(), ReconciliationTrigger.STARTUP);
        }
    }

    /**
     * Resume live runs when a broker session is (re)activated — e.g. after the user
     * refreshes their daily Zerodha access token. Without an application restart this
     * re-registers each live run's instrument subscriptions (so the new tick feed is
     * subscribed) and triggers a reconciliation to re-verify broker state. Work is
     * submitted to each run's executor to preserve the single-writer model.
     *
     * <p>Idempotent: also fires during startup (the bootstrap publishes this event),
     * overlapping harmlessly with the ApplicationReady subscription/reconciliation hooks.</p>
     */
    @EventListener
    public void onSessionActivated(SessionActivatedEvent event) {
        log.info("RunOrchestrator: SessionActivatedEvent (brokerAccountId={}) — resuming {} live run(s)",
                event.brokerAccountId(), runCache.size());
        for (RunCache.RunSnapshot snapshot : runCache.all()) {
            UUID runId = snapshot.run().id();
            executorFor(runId).submit(() -> {
                try {
                    registerSubscriptions(snapshot.run(), snapshot.legs(), snapshot.pairs());
                    reconciliationService.requestReconciliation(runId, ReconciliationTrigger.STARTUP);
                    log.info("RunOrchestrator: resumed runId={} after session activation", runId);
                } catch (Exception e) {
                    log.error("RunOrchestrator: failed to resume runId={} after session activation: {}",
                            runId, e.getMessage(), e);
                }
            });
        }
    }

    @EventListener
    public void onRunCreated(RunCreatedEvent event) {
        UUID runId = event.runId();
        executorFor(runId).submit(() -> {
            Run run = runRepository.findById(runId).orElse(null);
            if (run == null || !RunStatus.liveStatuses().contains(run.status())) {
                return;
            }
            loadRunIntoCache(run);
            List<Leg> legs = legRepository.findByRunIdOrderByLegNumber(runId);
            List<OptionPair> pairs = optionPairRepository.findByRunId(runId);
            registerSubscriptions(run, legs, pairs);
            log.info("RunOrchestrator: registered newly created runId={} status={}", runId, run.status());
        });
    }

    private void loadRunIntoCache(Run run) {
        if (!strategyRegistry.exists(run.strategyName())) {
            haltRunEvaluation(run.id(),
                    "Unknown strategy on startup: " + run.strategyName());
            log.warn("RunOrchestrator: halting runId={} with unknown strategy '{}'",
                    run.id(), run.strategyName());
        }

        List<Leg> legs = legRepository.findByRunIdOrderByLegNumber(run.id());
        List<OptionPair> pairs = optionPairRepository.findByRunId(run.id());
        runCache.put(run, legs, pairs);
        executorFor(run.id());
        log.info("RunOrchestrator: loaded run {} status={} legs={} pairs={}",
                run.id(), run.status(), legs.size(), pairs.size());
    }

    private void registerSubscriptions(Run run, List<Leg> legs, List<OptionPair> pairs) {
        if (isPhaseSpreadRun(run) && run.status() == RunStatus.ACTIVE) {
            refreshAllLegSubscriptions(run.id(), legs, pairs);
            return;
        }
        Set<Instrument> instruments = new HashSet<>();
        for (Leg leg : legs) {
            instruments.add(leg.instrument());
        }
        if (!instruments.isEmpty()) {
            subscriptionRegistry.register(run.id(), instruments);
        }
    }

    @PreDestroy
    public void shutdownExecutors() {
        log.info("RunOrchestrator: shutting down {} per-run executor(s)", runExecutors.size());
        runExecutors.values().forEach(ExecutorService::shutdown);
        runExecutors.forEach((id, exec) -> {
            try {
                if (!exec.awaitTermination(5, TimeUnit.SECONDS)) {
                    exec.shutdownNow();
                }
            } catch (InterruptedException e) {
                exec.shutdownNow();
                Thread.currentThread().interrupt();
            }
        });
    }

    // ── TickListener implementation ───────────────────────────────────────

    /**
     * Called by TickDispatcher on every incoming market tick.
     * Immediately submits per-run evaluation tasks and returns — never blocks.
     */
    @Override
    public void onTick(Quote quote) {
        Instrument instrument = quote.instrument();
        if (!subscriptionRegistry.isSubscribed(instrument)) {
            return;
        }

        for (RunCache.RunSnapshot snapshot : runCache.all()) {
            if (!EVALUABLE_STATUSES.contains(snapshot.run().status())) continue;
            UUID runId = snapshot.run().id();
            if (!subscriptionRegistry.runSubscribesTo(runId, instrument)) continue;

            EvalCoalescer coalescer = evalCoalescerFor(runId);
            if (!coalescer.inProgress().compareAndSet(false, true)) {
                coalescer.pending().set(true);
                continue;
            }
            executorFor(runId).submit(() -> {
                try {
                    evaluateRunOnTick(runId);
                } finally {
                    afterEvalCoalesced(runId);
                }
            });
        }
    }

    private EvalCoalescer evalCoalescerFor(UUID runId) {
        return evalCoalescers.computeIfAbsent(
                runId, id -> new EvalCoalescer(new AtomicBoolean(false), new AtomicBoolean(false)));
    }

    private void afterEvalCoalesced(UUID runId) {
        EvalCoalescer coalescer = evalCoalescers.get(runId);
        if (coalescer == null) return;
        if (coalescer.pending().compareAndSet(true, false)) {
            executorFor(runId).submit(() -> {
                try {
                    evaluateRunOnTick(runId);
                } finally {
                    afterEvalCoalesced(runId);
                }
            });
        } else {
            coalescer.inProgress().set(false);
        }
    }

    // ── Core tick evaluation ──────────────────────────────────────────────

    private void evaluateRunOnTick(UUID runId) {
        if (haltedRuns.contains(runId)) return;
        try {
            RunCache.RunSnapshot snapshot = runCache.get(runId).orElse(null);
            if (snapshot == null) return;
            Run run = snapshot.run();
            if (!EVALUABLE_STATUSES.contains(run.status())) return;

            List<Instrument> instruments = snapshot.legs().stream()
                    .map(Leg::instrument).toList();

            Map<Instrument, Quote> quotes = new HashMap<>();
            for (Instrument i : instruments) {
                quoteCache.get(i).ifPresent(q -> quotes.put(i, q));
            }

            // Update unrealised P&L from current quotes
            Money unrealised = calculateUnrealisedPnl(snapshot.legs(), quotes);
            run.updateUnrealisedPnl(unrealised);

            // Check max-loss before delegating to strategy (safety net)
            if (run.status() == RunStatus.ACTIVE && run.isMaxLossBreached()) {
                log.warn("RunOrchestrator: max-loss breached runId={} netPnl={} limit={}",
                         run.id(), run.netPnl(), run.maxLossLimit());
                auditRepository.save(AuditEvent.maxLossBreached(run.id(), run.netPnl(), run.maxLossLimit()));
                handleSquareOff(snapshot, "Max loss limit breached: " + run.netPnl());
                return;
            }

            // Delegate to strategy
            Strategy strategy = strategyRegistry.find(run.strategyName());
            StrategyContext ctx = buildStrategyContext(snapshot, quotes);

            StrategyAction action = strategy.evaluate(ctx, Map.copyOf(quotes));

            if (action instanceof NoOpAction) return;

            auditRepository.save(AuditEvent.strategyEvaluated(
                    run.id(), action.getClass().getSimpleName(), "TICK_EVALUATION"));

            switch (action) {
                case EnterSpreadAction enter    -> handleEntry(snapshot, enter);
                case SquareOffAction   squareOff -> handleSquareOff(snapshot, squareOff.reason());
                case RollPairAction    roll      -> handleRollPair(snapshot, roll);
                case ClosePairAction   close     -> handleClosePair(snapshot, close);
                case RecoveryAction    recovery  -> handleRecovery(snapshot, recovery);
                case NoOpAction        ignored   -> { /* handled above */ }
            }
        } catch (IllegalArgumentException e) {
            if (e.getMessage() != null && e.getMessage().contains("No strategy registered")) {
                haltRunEvaluation(runId, e.getMessage());
                return;
            }
            log.error("RunOrchestrator: error evaluating runId={}: {}", runId, e.getMessage(), e);
        } catch (Exception e) {
            log.error("RunOrchestrator: error evaluating runId={}: {}", runId, e.getMessage(), e);
        }
    }

    private void haltRunEvaluation(UUID runId, String reason) {
        if (!haltedRuns.add(runId)) return;
        log.error("RunOrchestrator: halting tick evaluation for runId={}: {}", runId, reason);
    }

    // ── Scheduled entry handling ──────────────────────────────────────────

    /**
     * @return true if entry proceeded (orders may still be placing); false if failed and recorded
     */
    private boolean handleScheduledEntry(Run run, ScheduledTaskFiredEvent event) {
        if (run.status() != RunStatus.SCHEDULED) {
            log.warn("RunOrchestrator: scheduled ENTRY ignored for runId={} status={}", run.id(), run.status());
            return false;
        }

        Optional<com.recurrentsolution.trading.domain.session.BrokerSession> sessionOpt =
                sessionRepository.findActiveSession();
        if (sessionOpt.isEmpty()) {
            log.warn("RunOrchestrator: no active broker session — cannot enter runId={}", run.id());
            failScheduledEntry(run, event, EntryFailureMessages.brokerSessionMissing());
            return false;
        }
        UUID sessionId = sessionOpt.get().id();

        PhaseSpreadConfig config = run.configSnapshot();
        List<SensexOptionInstrument> chain = instrumentMasterService.loadSensexOptions(run.expiryDate());
        SpreadLegSelection selection;
        EnterSpreadEntryPlanner.Plan plan;
        try {
            selection = strikeSelectionService.selectSpread(config, chain);
            plan = enterSpreadEntryPlanner.plan(run, selection);
        } catch (Exception e) {
            log.warn("RunOrchestrator: scheduled entry preparation failed runId={}: {}",
                    run.id(), e.getMessage());
            failScheduledEntry(run, event, e);
            return false;
        }

        run.transitionTo(RunStatus.ENTRY_IN_PROGRESS, "SCHEDULER", "Entry task fired");
        run.linkBrokerSession(sessionId);

        List<Leg> legs = plan.legs();
        List<BrokerOrder> pendingOrders = new ArrayList<>();
        for (int i = 0; i < plan.orderSequence().size(); i++) {
            EnterSpreadAction.LegDefinition def = plan.orderSequence().get(i);
            Leg leg = legs.get(i);
            BrokerOrder order = BrokerOrder.createPendingPlacement(
                    run.id(), leg.id(), def.instrument(), OrderType.MARKET, ProductType.NRML,
                    def.isBuy() ? TransactionSide.BUY : TransactionSide.SELL,
                    def.quantity(), null, true, false);
            pendingOrders.add(order);
        }

        persistRunAndLegsPairsAndOrders(run, plan.pairs(), legs, pendingOrders);
        runCache.put(run, legs, plan.pairs());
        executorFor(run.id());

        beginSequentialEntry(run, legs, pendingOrders);
        refreshRunCacheFromDb(run.id());

        log.info("RunOrchestrator: scheduled entry started runId={} legs={}", run.id(), legs.size());
        return true;
    }

    private void failScheduledEntry(Run run, ScheduledTaskFiredEvent event, Throwable cause) {
        failScheduledEntry(run, event, EntryFailureMessages.from(cause));
    }

    private void failScheduledEntry(Run run, ScheduledTaskFiredEvent event, String message) {
        run.recordEntryFailure(message);
        run.forceComplete(Instant.now(), "SYSTEM", message);
        persistRunStateTransitions(run);
        auditRepository.save(AuditEvent.scheduledEntryFailed(run.id(), message));
        markScheduledTaskCompleted(event);
        tearDownRunRuntime(run.id());
        log.warn("RunOrchestrator: scheduled entry failed — run COMPLETED runId={} reason={}",
                run.id(), message);
    }

    // ── Tick-driven entry handling ────────────────────────────────────────

    private void handleEntry(RunCache.RunSnapshot snapshot, EnterSpreadAction action) {
        Run run = snapshot.run();
        if (run.status() != RunStatus.AWAITING_ENTRY) {
            log.warn("RunOrchestrator: EnterSpreadAction ignored for runId={} status={}",
                     run.id(), run.status());
            return;
        }

        Optional<com.recurrentsolution.trading.domain.session.BrokerSession> sessionOpt =
                sessionRepository.findActiveSession();
        if (sessionOpt.isEmpty()) {
            log.warn("RunOrchestrator: no active broker session — cannot enter runId={}", run.id());
            return;
        }
        UUID sessionId = sessionOpt.get().id();

        // Build legs and BrokerOrders before any state transition
        List<Leg> newLegs = new ArrayList<>();
        List<BrokerOrder> pendingOrders = new ArrayList<>();
        int legNumber = 1;
        for (EnterSpreadAction.LegDefinition def : action.legs()) {
            Leg leg = Leg.create(run.id(), legNumber++, def.instrument(), def.optionType(),
                                 def.isBuy(), def.quantity(), def.strikePrice(), def.expiryDate());
            BrokerOrder order = BrokerOrder.createPendingPlacement(
                    run.id(), leg.id(), def.instrument(), OrderType.MARKET, ProductType.MIS,
                    def.isBuy() ? TransactionSide.BUY : TransactionSide.SELL,
                    def.quantity(), null, true, false);
            newLegs.add(leg);
            pendingOrders.add(order);
        }

        // 1. Persist legs and PENDING_PLACEMENT orders (inside tx)
        run.transitionTo(RunStatus.ACTIVE, "TICK_EVALUATION", "EnterSpreadAction received");
        run.linkBrokerSession(sessionId);
        run.recordEntry(Instant.now(), quoteCache.get(newLegs.get(0).instrument())
                .map(Quote::lastTradedPrice).orElse(Money.ZERO));
        persistRunAndLegsAndOrders(run, newLegs, pendingOrders);

        // Register instruments for WS subscription
        Set<Instrument> instruments = new HashSet<>();
        for (Leg leg : newLegs) instruments.add(leg.instrument());
        subscriptionRegistry.register(run.id(), instruments);

        // Update in-memory cache with legs
        List<Leg> allLegs = new ArrayList<>(snapshot.legs());
        allLegs.addAll(newLegs);
        runCache.put(run, allLegs, snapshot.pairs());

        // 2. Place orders with broker (outside tx — network calls)
        for (int i = 0; i < newLegs.size(); i++) {
            Leg leg      = newLegs.get(i);
            BrokerOrder order = pendingOrders.get(i);
            placeEntryOrder(run, leg, order);
        }
        refreshRunCacheFromDb(run.id());
    }

    // ── Roll / close pair handling ────────────────────────────────────────

    private void handleRollPair(RunCache.RunSnapshot snapshot, RollPairAction action) {
        Run run = snapshot.run();
        if (run.status() != RunStatus.ACTIVE) return;
        if (hasPendingOrderWork(run.id())) return;

        PairType pairType = action.pairType();
        OptionPair pair = snapshot.pairOfType(pairType).orElse(null);
        if (pair == null || pair.status() != PairStatus.ACTIVE) return;

        Leg shortLeg = findLeg(snapshot, pair.shortLegId());
        Leg longLeg = findLeg(snapshot, pair.longLegId());
        if (shortLeg == null || longLeg == null) return;
        if (shortLeg.status() != LegStatus.ACTIVE || longLeg.status() != LegStatus.ACTIVE) return;

        PhaseSpreadConfig config = run.configSnapshot();
        List<SensexOptionInstrument> chain = instrumentMasterService.loadSensexOptions(run.expiryDate());
        PairLegSelection selection = pairType == PairType.CE
                ? strikeSelectionService.selectCePair(config, chain)
                : strikeSelectionService.selectPePair(config, chain);

        boolean samePair = selection.shortLeg().instrument().equals(shortLeg.instrument())
                && selection.longLeg().instrument().equals(longLeg.instrument());
        if (samePair) {
            log.info("RunOrchestrator: roll resolves to same pair, skipping broker round-trip runId={} pairType={} phase={}",
                    run.id(), pairType, pair.phase());
            incrementPhaseOwnerAndRefresh(run, pairType);
            return;
        }

        pendingRolls.put(run.id(), new PendingRoll(
                pairType, RollStage.CLOSING, PairLegStage.COVER_SHORT, pair.id(),
                shortLeg.id(), longLeg.id(), null, null, null,
                shortLeg.instrument()));

        log.info("RunOrchestrator: rolling {} pair runId={} phase={}", pairType, run.id(), pair.phase());
        placePairExitOrder(run, shortLeg);
    }

    private void handleClosePair(RunCache.RunSnapshot snapshot, ClosePairAction action) {
        Run run = snapshot.run();
        if (run.status() != RunStatus.ACTIVE) return;
        if (hasPendingOrderWork(run.id())) return;

        PairType pairType = action.pairType();
        OptionPair pair = snapshot.pairOfType(pairType).orElse(null);
        if (pair == null || pair.status() != PairStatus.ACTIVE) return;

        Leg shortLeg = findLeg(snapshot, pair.shortLegId());
        Leg longLeg = findLeg(snapshot, pair.longLegId());
        if (shortLeg == null || longLeg == null) return;
        if (shortLeg.status() != LegStatus.ACTIVE && longLeg.status() != LegStatus.ACTIVE) return;

        pendingPairCloses.put(run.id(), new PendingPairClose(pairType, PairLegStage.COVER_SHORT));
        log.info("RunOrchestrator: final close {} pair runId={} reason={}", pairType, run.id(), action.reason());

        if (shortLeg.status() == LegStatus.ACTIVE) {
            placePairExitOrder(run, shortLeg);
        } else if (longLeg.status() == LegStatus.ACTIVE) {
            pendingPairCloses.put(run.id(), new PendingPairClose(pairType, PairLegStage.COVER_LONG));
            placePairExitOrder(run, longLeg);
        }
    }

    private void placePairExitOrder(Run run, Leg leg) {
        BrokerOrder exitOrder = BrokerOrder.createPendingPlacement(
                run.id(), leg.id(), leg.instrument(), OrderType.MARKET, productTypeFor(run),
                leg.isBuy() ? TransactionSide.SELL : TransactionSide.BUY,
                leg.quantity(), null, false, true);
        persistOrder(exitOrder);
        placeExitOrder(run, leg, exitOrder);
    }

    // ── Square-off handling ───────────────────────────────────────────────

    private void handleSquareOff(RunCache.RunSnapshot snapshot, String reason) {
        UUID runId = snapshot.run().id();
        // Reconcile cache with DB before mutating — avoids stale @Version on long-lived ACTIVE runs
        // and recovers if a prior square-off attempt transitioned in-memory but failed to persist.
        refreshRunCacheFromDb(runId);
        snapshot = runCache.get(runId).orElse(null);
        if (snapshot == null) return;

        Run run = snapshot.run();
        if (run.status() == RunStatus.SQUARING_OFF) {
            log.debug("RunOrchestrator: runId={} already SQUARING_OFF, skipping", run.id());
            return;
        }
        if (run.status() != RunStatus.ACTIVE
                && run.status() != RunStatus.RECOVERY_PENDING
                && run.status() != RunStatus.DEGRADED) {
            log.warn("RunOrchestrator: SquareOff ignored for runId={} status={}", run.id(), run.status());
            return;
        }

        haltedRuns.remove(run.id());

        run.transitionTo(RunStatus.SQUARING_OFF, "TICK_EVALUATION", reason);
        persistRunStateTransitions(run);
        clearPendingOrderWork(run.id());
        runCache.put(run, snapshot.legs(), snapshot.pairs());

        boolean hasActiveLegs = snapshot.legs().stream().anyMatch(l -> l.status() == LegStatus.ACTIVE);
        if (!hasActiveLegs) {
            completeRun(run, snapshot.legs());
            return;
        }

        beginSquareOff(run, snapshot);
    }

    // ── Reconciliation & recovery execution ───────────────────────────────

    @EventListener
    public void onReconciliationRequested(ReconciliationRequestedEvent event) {
        UUID runId = event.runId();
        AtomicBoolean inFlight = reconciliationInFlight.computeIfAbsent(runId, id -> new AtomicBoolean(false));
        if (!inFlight.compareAndSet(false, true)) {
            pendingReconciliationTriggers.put(runId, event.trigger());
            return;
        }

        executorFor(runId).submit(() -> {
            try {
                ReconciliationTrigger trigger = event.trigger();
                while (true) {
                    pendingReconciliationTriggers.remove(runId);
                    try {
                        handleReconciliation(runId, trigger);
                    } catch (Exception e) {
                        log.error("RunOrchestrator: reconciliation failed runId={} trigger={}",
                                runId, trigger, e);
                    }
                    ReconciliationTrigger pending = pendingReconciliationTriggers.remove(runId);
                    if (pending == null) {
                        break;
                    }
                    trigger = pending;
                }
            } finally {
                inFlight.set(false);
                ReconciliationTrigger pending = pendingReconciliationTriggers.remove(runId);
                if (pending != null) {
                    reconciliationService.requestReconciliation(runId, pending);
                }
            }
        });
    }

    private void handleReconciliation(UUID runId, ReconciliationTrigger trigger) {
        if (trigger == ReconciliationTrigger.POST_EXECUTION && isWithinPostExecutionGrace(runId)) {
            log.debug("RunOrchestrator: skipping POST_EXECUTION reconciliation within grace runId={}", runId);
            return;
        }
        Run run = runRepository.findById(runId).orElse(null);
        if (run == null || run.status() == RunStatus.COMPLETED) {
            return;
        }

        RunAggregateSnapshot aggregate = aggregateSnapshotBuilder.build(run);
        BrokerStateSnapshot broker;
        try {
            broker = brokerSnapshotBuilder.buildForLegs(aggregate.legs());
        } catch (Exception e) {
            log.error("RunOrchestrator: broker snapshot failed runId={}: {}", runId, e.getMessage());
            return;
        }

        ReconciliationResult result = reconciliationService.reconcile(aggregate, broker);
        reconciliationTimestampHolder.record(result.comparedAt());
        reconciliationCache.put(runId, result);

        String triggerName = trigger.name();
        if (result.isMatched()) {
            consecutiveMismatchCounts.remove(runId);
            auditRepository.save(AuditEvent.reconciliationMatched(runId, triggerName));
            log.debug("RunOrchestrator: reconciliation MATCHED runId={} trigger={}", runId, trigger);
            if (run.status() == RunStatus.RECOVERY_PENDING) {
                run.transitionTo(RunStatus.ACTIVE, "RECONCILIATION", "Drift resolved");
                persistRunStateTransitions(run);
                refreshRunCacheFromDb(runId);
            }
            return;
        }

        auditRepository.save(AuditEvent.reconciliationMismatch(
                runId, triggerName, result.mismatches().size()));
        log.warn("RunOrchestrator: reconciliation MISMATCH runId={} trigger={} count={}",
                runId, trigger, result.mismatches().size());

        boolean alreadyInFailureState = run.status() == RunStatus.RECOVERY_PENDING
                || run.status() == RunStatus.MANUAL_INTERVENTION_REQUIRED;

        if (!alreadyInFailureState) {
            // Debounce transient drift: a single mismatch cycle can be caused by broker/WS
            // fill-propagation lag or a mid-roll state that self-corrects on the next cycle.
            // Require N consecutive mismatches before freezing a healthy run. Manual and
            // post-execution triggers bypass the debounce and act immediately.
            boolean immediate = trigger == ReconciliationTrigger.MANUAL_RECOVERY
                    || trigger == ReconciliationTrigger.POST_EXECUTION;
            int confirmations = consecutiveMismatchCounts.merge(runId, 1, Integer::sum);
            if (!immediate && confirmations < MISMATCH_CONFIRMATIONS_BEFORE_RECOVERY) {
                log.info("RunOrchestrator: tentative drift runId={} trigger={} confirmation {}/{}"
                                + " — re-verifying on next cycle before freezing",
                        runId, trigger, confirmations, MISMATCH_CONFIRMATIONS_BEFORE_RECOVERY);
                return;
            }
            run.transitionTo(RunStatus.RECOVERY_PENDING, "RECONCILIATION",
                    "Broker drift detected: " + result.mismatches().size() + " mismatch(es)");
            run.recordRecoveryAttempt("Reconciliation " + triggerName);
            persistRunStateTransitions(run);
            aggregate = aggregateSnapshotBuilder.build(run);
        }
        consecutiveMismatchCounts.remove(runId);

        boolean shouldExecuteRecovery = trigger == ReconciliationTrigger.MANUAL_RECOVERY
                || trigger == ReconciliationTrigger.POST_EXECUTION;

        if (!shouldExecuteRecovery) {
            log.info("RunOrchestrator: mismatch recorded for runId={} trigger={} — awaiting user recovery",
                    runId, trigger);
            return;
        }

        RecoveryPlan plan = recoveryPlanner.plan(result, aggregate, trigger);
        RunCache.RunSnapshot snapshot = runCache.get(runId).orElse(
                new RunCache.RunSnapshot(run, aggregate.legs(), List.of()));
        executeRecoveryPlan(snapshot, plan, broker);

        if (trigger == ReconciliationTrigger.MANUAL_RECOVERY) {
            finalizeManualRecovery(runId);
        }
    }

    private void finalizeManualRecovery(UUID runId) {
        Run run = runRepository.findById(runId).orElse(null);
        if (run == null || run.status() == RunStatus.COMPLETED) {
            return;
        }

        RunAggregateSnapshot aggregate = aggregateSnapshotBuilder.build(run);
        BrokerStateSnapshot broker;
        try {
            broker = brokerSnapshotBuilder.buildForLegs(aggregate.legs());
        } catch (Exception e) {
            log.error("RunOrchestrator: post-recovery reconcile failed runId={}: {}", runId, e.getMessage());
            return;
        }

        ReconciliationResult result = reconciliationService.reconcile(aggregate, broker);
        reconciliationCache.put(runId, result);

        if (result.isMatched() && run.status() == RunStatus.RECOVERY_PENDING) {
            run.transitionTo(RunStatus.ACTIVE, "RECONCILIATION", "Manual recovery resolved drift");
            persistRunStateTransitions(run);
            refreshRunCacheFromDb(runId);
            auditRepository.save(AuditEvent.reconciliationMatched(runId, "MANUAL_RECOVERY"));
            log.info("RunOrchestrator: manual recovery succeeded runId={}", runId);
        }
    }

    private void executeRecoveryPlan(
            RunCache.RunSnapshot snapshot,
            RecoveryPlan plan,
            BrokerStateSnapshot broker) {
        if (plan.isEmpty()) return;

        Run run = snapshot.run();
        for (RecoveryStep step : plan.steps()) {
            try {
                executeRecoveryStep(run, snapshot, step, broker);
                auditRepository.save(AuditEvent.recoveryStepExecuted(
                        run.id(), step.type().name(), step.description()));
            } catch (Exception e) {
                log.error("RunOrchestrator: recovery step {} failed runId={}: {}",
                        step.type(), run.id(), e.getMessage(), e);
                run.transitionTo(RunStatus.DEGRADED, "RECOVERY_FAILED", step.type().name());
                persistRunStateTransitions(run);
                break;
            }
        }

        refreshRunCacheFromDb(run.id());
    }

    private void executeRecoveryStep(
            Run run,
            RunCache.RunSnapshot snapshot,
            RecoveryStep step,
            BrokerStateSnapshot broker) {
        switch (step.type()) {
            case SYNC_STATUS -> executeSyncStatus(run, step, broker);
            case IMPORT_POSITION -> executeImportPosition(run, step, broker);
            case IMPORT_ORDER -> executeImportOrder(run, step, broker);
            case SYNC_QUANTITY -> executeSyncQuantity(run, step, broker);
            case MARK_COMPLETED -> executeMarkCompleted(run, snapshot);
            case REBUILD_MEMORY -> refreshRunCacheFromDb(run.id());
            case MANUAL_INTERVENTION -> executeManualIntervention(run);
            case CLOSE_ORPHAN_POSITION -> log.warn(
                    "RunOrchestrator: CLOSE_ORPHAN_POSITION not automated runId={}", run.id());
        }
    }

    private void executeSyncStatus(Run run, RecoveryStep step, BrokerStateSnapshot broker) {
        String brokerOrderId = step.params().get("brokerOrderId");
        if (brokerOrderId != null) {
            syncOrderByBrokerId(run.id(), brokerOrderId, broker);
            return;
        }

        for (BrokerOrder order : orderRepository.findByRunIdOrderByCreatedAt(run.id())) {
            if (order.isTerminal() || order.brokerOrderId() == null) continue;
            syncOrderByBrokerId(run.id(), order.brokerOrderId(), broker);
        }

        for (BrokerOrder order : orderRepository.findByRunIdOrderByCreatedAt(run.id())) {
            if (order.status() != BrokerOrderStatus.PENDING_PLACEMENT
                    && order.status() != BrokerOrderStatus.PLACEMENT_FAILED) {
                continue;
            }
            String tag = buildClientTag(order.id());
            brokerClient.fetchOrderByTag(tag).ifPresent(response -> {
                if (order.brokerOrderId() == null) {
                    order.recordPlaced(response.brokerOrderId(), Instant.now());
                    persistOrder(order);
                }
                if (OrderTransitionHelper.applyTransition(order, response)) {
                    persistOrder(order);
                    advanceLegsAfterOrderSync(order);
                }
            });
        }
    }

    private void syncOrderByBrokerId(UUID runId, String brokerOrderId, BrokerStateSnapshot broker) {
        BrokerOrder order = orderRepository.findByRunIdOrderByCreatedAt(runId).stream()
                .filter(o -> brokerOrderId.equals(o.brokerOrderId()))
                .findFirst()
                .orElse(null);
        if (order == null || order.isTerminal()) return;

        BrokerOrderSnapshot brokerSnap = broker.orders().stream()
                .filter(o -> brokerOrderId.equals(o.brokerOrderId()))
                .findFirst()
                .orElse(null);

        if (brokerSnap != null) {
            if (OrderTransitionHelper.applyTransition(order, brokerSnap)) {
                persistOrder(order);
                advanceLegsAfterOrderSync(order);
            }
            return;
        }

        try {
            BrokerClient.OrderStatusResponse response = brokerClient.fetchOrderStatus(brokerOrderId);
            if (OrderTransitionHelper.applyTransition(order, response)) {
                persistOrder(order);
                advanceLegsAfterOrderSync(order);
            }
        } catch (Exception e) {
            log.warn("RunOrchestrator: fetchOrderStatus failed for {}: {}", brokerOrderId, e.getMessage());
        }
    }

    private void executeImportPosition(Run run, RecoveryStep step, BrokerStateSnapshot broker) {
        UUID legId = parseUuid(step.params().get("legId"));
        Leg leg = legRepository.findByRunIdOrderByLegNumber(run.id()).stream()
                .filter(l -> legId == null || l.id().equals(legId))
                .findFirst()
                .orElse(null);
        if (leg == null) return;

        BrokerPosition position = broker.positions().stream()
                .filter(p -> p.token() == leg.instrument().token())
                .filter(p -> p.side().equalsIgnoreCase(leg.side()))
                .findFirst()
                .orElse(null);
        if (position == null) return;

        if (leg.status() == LegStatus.PENDING) {
            leg.recordEntryOrderPlaced(UUID.randomUUID());
        }
        if (leg.status() == LegStatus.ENTRY_ORDERED) {
            Money avg = broker.orders().stream()
                    .filter(o -> o.instrument() != null
                            && o.instrument().token() == leg.instrument().token())
                    .map(BrokerOrderSnapshot::averagePrice)
                    .filter(p -> p != null && !p.isZero())
                    .findFirst()
                    .orElse(Money.ZERO);
            leg.recordEntryFilled(avg, Instant.now());
            persistLeg(leg);
            log.info("RunOrchestrator: IMPORT_POSITION legId={} runId={}", leg.id(), run.id());
        }
    }

    private void executeImportOrder(Run run, RecoveryStep step, BrokerStateSnapshot broker) {
        String brokerOrderId = step.params().get("brokerOrderId");
        if (brokerOrderId != null) {
            BrokerOrderSnapshot snap = broker.orders().stream()
                    .filter(o -> brokerOrderId.equals(o.brokerOrderId()))
                    .findFirst()
                    .orElse(null);
            if (snap != null) {
                linkOrUpdateOrderFromBroker(run, snap);
            }
            return;
        }

        for (BrokerOrder order : orderRepository.findByRunIdOrderByCreatedAt(run.id())) {
            if (order.status() != BrokerOrderStatus.PENDING_PLACEMENT
                    && order.status() != BrokerOrderStatus.PLACEMENT_FAILED) {
                continue;
            }
            brokerClient.fetchOrderByTag(buildClientTag(order.id()))
                    .ifPresent(response -> {
                        order.recordPlaced(response.brokerOrderId(), Instant.now());
                        OrderTransitionHelper.applyTransition(order, response);
                        persistOrder(order);
                    });
        }
    }

    private void linkOrUpdateOrderFromBroker(Run run, BrokerOrderSnapshot snap) {
        BrokerOrder existing = orderRepository.findByRunIdOrderByCreatedAt(run.id()).stream()
                .filter(o -> snap.brokerOrderId().equals(o.brokerOrderId()))
                .findFirst()
                .orElse(null);
        if (existing != null) {
            OrderTransitionHelper.applyTransition(existing, snap);
            persistOrder(existing);
            return;
        }
        log.warn("RunOrchestrator: EXTRA_ORDER {} on runId={} — manual review may be required",
                snap.brokerOrderId(), run.id());
    }

    private void executeSyncQuantity(Run run, RecoveryStep step, BrokerStateSnapshot broker) {
        UUID legId = parseUuid(step.params().get("legId"));
        if (legId == null) return;

        Leg leg = legRepository.findByRunIdOrderByLegNumber(run.id()).stream()
                .filter(l -> l.id().equals(legId))
                .findFirst()
                .orElse(null);
        if (leg == null) return;

        BrokerPosition position = broker.positions().stream()
                .filter(p -> p.token() == leg.instrument().token())
                .findFirst()
                .orElse(null);
        if (position == null) return;

        for (BrokerOrder order : orderRepository.findByRunIdOrderByCreatedAt(run.id())) {
            if (!order.legId().equals(leg.id()) || order.isTerminal()) continue;
            BrokerOrderSnapshot brokerOrder = broker.orders().stream()
                    .filter(o -> order.brokerOrderId() != null
                            && order.brokerOrderId().equals(o.brokerOrderId()))
                    .findFirst()
                    .orElse(null);
            if (brokerOrder != null && brokerOrder.filledQuantity() > order.filledQuantity()) {
                OrderTransitionHelper.applyTransition(order, brokerOrder);
                persistOrder(order);
            }
        }
    }

    private void executeMarkCompleted(Run run, RunCache.RunSnapshot snapshot) {
        List<Leg> legs = legRepository.findByRunIdOrderByLegNumber(run.id());
        for (Leg leg : legs) {
            if (leg.isClosed() || leg.isFailed()) continue;
            if (leg.status() == LegStatus.EXIT_ORDERED) {
                leg.recordExitFilled(Money.ZERO, Instant.now());
            } else if (leg.status() == LegStatus.ACTIVE) {
                leg.transitionTo(LegStatus.FAILED);
            }
            persistLeg(leg);
        }
        if (run.status() != RunStatus.COMPLETED) {
            completeRun(run, legs);
        }
    }

    private void executeManualIntervention(Run run) {
        if (run.status() != RunStatus.MANUAL_INTERVENTION_REQUIRED) {
            run.transitionTo(RunStatus.MANUAL_INTERVENTION_REQUIRED,
                    "RECONCILIATION", "Unresolvable broker drift");
            persistRunStateTransitions(run);
            haltRunEvaluation(run.id(), "Reconciliation requires manual intervention");
        }
    }

    private void requestPostExecutionReconciliation(UUID runId) {
        reconciliationService.requestReconciliation(runId, ReconciliationTrigger.POST_EXECUTION);
    }

    private static UUID parseUuid(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // ── Recovery handling (order failure) ─────────────────────────────────

    private void handleRecovery(RunCache.RunSnapshot snapshot, RecoveryAction action) {
        Run run = snapshot.run();
        run.transitionTo(RunStatus.RECOVERY_PENDING, "ORDER_FAILURE", action.reason());
        run.recordRecoveryAttempt(action.reason());
        persistRunStateTransitions(run);
        runCache.put(run, snapshot.legs(), snapshot.pairs());
        auditRepository.save(AuditEvent.recoveryStarted(run.id(), run.recoveryAttempts(), action.reason()));
        log.warn("RunOrchestrator: runId={} entered RECOVERY_PENDING attempt={}",
                 run.id(), run.recoveryAttempts());
    }

    // ── Order placement helpers ───────────────────────────────────────────

    private void placeEntryOrder(Run run, Leg leg, BrokerOrder order) {
        try {
            String brokerOrderId = brokerClient.placeOrder(new BrokerClient.OrderRequest(
                    order.instrument(), order.orderType(), order.productType(),
                    order.transactionSide() == TransactionSide.BUY,
                    order.quantity(), null,
                    buildClientTag(order.id())));

            order.recordPlaced(brokerOrderId, Instant.now());
            leg.recordEntryOrderPlaced(order.id());
            persistLegAndOrder(leg, order);
            lastOrderPlacementAt.put(run.id(), Instant.now());
            auditRepository.save(AuditEvent.orderPlaced(
                    run.id(), leg.id(), brokerOrderId,
                    order.instrument().tradingSymbol(),
                    order.transactionSide().name(), order.quantity()));
            log.info("RunOrchestrator: entry order placed runId={} legId={} brokerOrderId={}",
                     run.id(), leg.id(), brokerOrderId);
            requestPostExecutionReconciliation(run.id());
        } catch (Exception e) {
            log.error("RunOrchestrator: entry order FAILED runId={} legId={}: {}",
                      run.id(), leg.id(), e.getMessage(), e);
            order.recordPlacementFailed(e.getMessage());
            persistOrder(order);
            handleOrderFailure(run, order, e.getMessage());
        }
    }

    private void placeExitOrder(Run run, Leg leg, BrokerOrder order) {
        try {
            String brokerOrderId = brokerClient.placeOrder(new BrokerClient.OrderRequest(
                    order.instrument(), order.orderType(), order.productType(),
                    order.transactionSide() == TransactionSide.BUY,
                    order.quantity(), null,
                    buildClientTag(order.id())));

            order.recordPlaced(brokerOrderId, Instant.now());
            leg.recordExitOrderPlaced(order.id());
            persistLegAndOrder(leg, order);
            lastOrderPlacementAt.put(run.id(), Instant.now());
            auditRepository.save(AuditEvent.orderPlaced(
                    run.id(), leg.id(), brokerOrderId,
                    order.instrument().tradingSymbol(),
                    order.transactionSide().name(), order.quantity()));
            log.info("RunOrchestrator: exit order placed runId={} legId={} brokerOrderId={}",
                     run.id(), leg.id(), brokerOrderId);
            requestPostExecutionReconciliation(run.id());
        } catch (Exception e) {
            log.error("RunOrchestrator: exit order FAILED runId={} legId={}: {}",
                      run.id(), leg.id(), e.getMessage(), e);
            order.recordPlacementFailed(e.getMessage());
            persistOrder(order);
            handleOrderFailure(run, order, e.getMessage());
        }
    }

    private void handleOrderFailure(Run run, BrokerOrder order, String reason) {
        RunCache.RunSnapshot snapshot = runCache.get(run.id()).orElse(null);
        if (snapshot == null) return;
        Strategy strategy = strategyRegistry.find(run.strategyName());
        List<Leg> legs = snapshot.legs();
        StrategyContext ctx = run.toStrategyContext(
                legs.stream().map(Leg::instrument).toList(),
                (int) snapshot.openLegCount(),
                (int) snapshot.closedLegCount());
        StrategyAction recovery = strategy.onOrderFailure(ctx,
                order.brokerOrderId() != null ? order.brokerOrderId() : order.id().toString(), reason);
        if (recovery instanceof RecoveryAction r) {
            handleRecovery(snapshot, r);
        } else if (recovery instanceof SquareOffAction s) {
            handleSquareOff(snapshot, s.reason());
        }
    }

    // ── Event listeners ───────────────────────────────────────────────────

    /**
     * Manual square-off requested via REST → SquareOffRunUseCase → this event.
     */
    @EventListener
    public void onSquareOffRequested(SquareOffRequestedEvent event) {
        UUID runId = event.runId();
        executorFor(runId).submit(() -> {
            RunCache.RunSnapshot snapshot = runCache.get(runId).orElse(null);
            if (snapshot == null) {
                Run run = runRepository.findById(runId).orElse(null);
                if (run == null) {
                    log.warn("RunOrchestrator: SquareOffRequestedEvent for unknown runId={}", runId);
                    return;
                }
                List<Leg> legs = legRepository.findByRunIdOrderByLegNumber(runId);
                List<OptionPair> pairs = optionPairRepository.findByRunId(runId);
                runCache.put(run, legs, pairs);
                snapshot = new RunCache.RunSnapshot(run, legs, pairs);
            }
            handleSquareOff(snapshot, event.reason() + " [manual by " + event.initiatedBy() + "]");
        });
    }

    /**
     * Manual force-complete requested via REST → ForceCompleteRunUseCase → this event.
     */
    @EventListener
    public void onForceCompleteRequested(ForceCompleteRequestedEvent event) {
        UUID runId = event.runId();
        executorFor(runId).submit(() -> {
            try {
                handleForceComplete(runId, event.initiatedBy(), event.reason());
            } catch (Exception e) {
                log.error("RunOrchestrator: force-complete failed for runId={}", runId, e);
            }
        });
    }

    private void handleForceComplete(UUID runId, String initiatedBy, String reason) {
        RunCache.RunSnapshot snapshot = runCache.get(runId).orElse(null);
        Run run;
        List<Leg> legs;
        List<OptionPair> pairs;

        if (snapshot != null) {
            run = snapshot.run();
            legs = new ArrayList<>(snapshot.legs());
            pairs = snapshot.pairs();
        } else {
            run = runRepository.findById(runId).orElse(null);
            if (run == null) {
                log.warn("RunOrchestrator: ForceCompleteRequestedEvent for unknown runId={}", runId);
                return;
            }
            legs = legRepository.findByRunIdOrderByLegNumber(runId);
            pairs = optionPairRepository.findByRunId(runId);
        }

        if (run.status() == RunStatus.COMPLETED) {
            log.debug("RunOrchestrator: runId={} already COMPLETED, skipping force-complete", runId);
            return;
        }

        for (Leg leg : legs) {
            if (leg.isClosed() || leg.isFailed()) continue;
            leg.transitionTo(LegStatus.FAILED);
            persistLeg(leg);
        }

        run.forceComplete(Instant.now(), initiatedBy, reason);
        persistRunStateTransitions(run);
        tearDownRunRuntime(runId);

        log.info("RunOrchestrator: run FORCE-COMPLETED runId={} by={}", runId, initiatedBy);
    }

    /**
     * Scheduled task fired event from background poller.
     */
    @EventListener
    public void onScheduledTaskFired(ScheduledTaskFiredEvent event) {
        UUID runId = event.runId();
        executorFor(runId).submit(() -> {
            try {
                log.info("RunOrchestrator: handling ScheduledTaskFiredEvent for runId={}, taskType={}",
                        runId, event.taskType());

                Run run = runRepository.findById(runId).orElse(null);
                if (run == null) {
                    log.warn("RunOrchestrator: ScheduledTaskFiredEvent for unknown runId={}", runId);
                    return;
                }

                if (event.taskType() == com.recurrentsolution.trading.domain.scheduler.TaskType.ENTRY) {
                    if (handleScheduledEntry(run, event)) {
                        markScheduledTaskCompleted(event);
                    }
                } else if (event.taskType() == com.recurrentsolution.trading.domain.scheduler.TaskType.EXIT) {
                    if (run.status() != RunStatus.ACTIVE) {
                        log.warn("RunOrchestrator: EXIT task fired for runId={} but status is {}, skipping",
                                runId, run.status());
                        markScheduledTaskCompleted(event);
                        if (run.status().isTerminal() || run.status().isFailureState()) {
                            tearDownRunRuntime(runId);
                        }
                        return;
                    }

                    RunCache.RunSnapshot snapshot = runCache.get(runId).orElse(null);
                    if (snapshot == null) {
                        List<Leg> legs = legRepository.findByRunIdOrderByLegNumber(runId);
                        List<OptionPair> pairs = optionPairRepository.findByRunId(runId);
                        snapshot = new RunCache.RunSnapshot(run, legs, pairs);
                        runCache.put(run, legs, pairs);
                    }

                    log.info("RunOrchestrator: initiating scheduled square-off for runId={}", runId);
                    handleSquareOff(snapshot, "Scheduled exit task fired");
                    markScheduledTaskCompleted(event);
                }
            } catch (Exception e) {
                log.error("RunOrchestrator: error handling ScheduledTaskFiredEvent for runId={}", runId, e);
            }
        });
    }

    private void markScheduledTaskCompleted(ScheduledTaskFiredEvent event) {
        scheduledTaskRepository.markFired(event.taskId(), Instant.now());
        log.debug("RunOrchestrator: marked scheduled task FIRED id={} runId={}",
                event.taskId(), event.runId());
    }

    private boolean isWithinPostExecutionGrace(UUID runId) {
        Instant placedAt = lastOrderPlacementAt.get(runId);
        if (placedAt == null) {
            return false;
        }
        return Instant.now().isBefore(placedAt.plus(POST_EXECUTION_RECONCILIATION_GRACE));
    }

    /**
     * Order fill/reject update from KiteWebSocketAdapter via Spring event.
     */
    @EventListener
    public void onOrderUpdate(OrderUpdateEvent event) {
        orderUpdateResolver.resolveOrRetry(event, order -> {
            UUID runId = order.runId();
            executorFor(runId).submit(() -> processOrderUpdate(event, order.id()));
        });
    }

    private void processOrderUpdate(OrderUpdateEvent event, UUID orderId) {
        BrokerOrder order = orderRepository.findById(orderId).orElse(null);
        if (order == null) return;

        if (order.brokerOrderId() == null
                && event.brokerOrderId() != null
                && !event.brokerOrderId().isBlank()) {
            order.recordPlaced(event.brokerOrderId(), event.receivedAt());
        }

        boolean changed = OrderUpdateApplier.applyEventTransition(order, event);
        if (changed) {
            persistOrder(order);
            persistOrderAudit(order);
        } else if (order.isTerminal()) {
            return;
        }

        advanceLegsAfterOrderSync(order);
    }

    /**
     * Advance leg/run state after order status is persisted (WS path or reconciliation SYNC_STATUS).
     */
    private void advanceLegsAfterOrderSync(BrokerOrder order) {
        RunCache.RunSnapshot snapshot = runCache.get(order.runId()).orElse(null);
        if (snapshot == null) return;

        Run run = snapshot.run();
        Leg leg = legRepository.findByRunIdOrderByLegNumber(run.id()).stream()
                .filter(l -> l.id().equals(order.legId()))
                .findFirst().orElse(null);
        if (leg == null) return;

        Instant at = order.filledAt() != null ? order.filledAt() : Instant.now();
        Money avgPrice = order.averagePrice() != null && !order.averagePrice().isZero()
                ? order.averagePrice() : Money.ZERO;

        if (order.status() == BrokerOrderStatus.COMPLETE && order.isFullyFilled()) {
            advanceLegOnCompleteFill(run, leg, order, avgPrice, at);
        } else if (order.status() == BrokerOrderStatus.REJECTED) {
            log.warn("RunOrchestrator: order REJECTED runId={} legId={} reason={}",
                    run.id(), leg.id(), order.statusMessage());
            handleOrderFailure(run, order, order.statusMessage());
        } else if (order.status() == BrokerOrderStatus.CANCELLED) {
            handleOrderCancelled(run, leg, order);
        }
    }

    private void advanceLegOnCompleteFill(Run run, Leg leg, BrokerOrder order, Money avgPrice, Instant at) {
        if (order.isEntryOrder() && leg.status() == LegStatus.ENTRY_ORDERED) {
            leg.recordEntryFilled(avgPrice, at);
            persistLeg(leg);
            log.info("RunOrchestrator: leg ACTIVE runId={} legId={}", run.id(), leg.id());

            List<Leg> updatedLegs = legRepository.findByRunIdOrderByLegNumber(run.id());
            List<OptionPair> pairs = optionPairRepository.findByRunId(run.id());
            runCache.put(run, updatedLegs, pairs);

            if (advanceSequentialEntryOnFill(run, updatedLegs, pairs, avgPrice)) return;
            if (advanceRollOpeningOnEntryFill(run, leg, updatedLegs, pairs)) return;
            if (run.status() == RunStatus.ENTRY_IN_PROGRESS
                    && pendingEntries.get(run.id()) == null
                    && updatedLegs.size() >= 4
                    && updatedLegs.stream().allMatch(l -> l.status() == LegStatus.ACTIVE)) {
                activateRunAfterEntry(run, updatedLegs, pairs, avgPrice);
            }
        } else if (order.isExitOrder() && leg.status() == LegStatus.EXIT_ORDERED) {
            leg.recordExitFilled(avgPrice, at);
            run.addRealisedPnl(leg.legPnl());
            persistLeg(leg);
            persistRunOnly(run);
            log.info("RunOrchestrator: leg CLOSED runId={} legId={} pnl={}",
                    run.id(), leg.id(), leg.legPnl());

            List<Leg> updatedLegs = legRepository.findByRunIdOrderByLegNumber(run.id());
            List<OptionPair> pairs = optionPairRepository.findByRunId(run.id());
            runCache.put(run, updatedLegs, pairs);

            if (advanceSquareOffOnExitFill(run, leg, updatedLegs, pairs)) return;
            if (advanceRollCloseOnExitFill(run, leg, updatedLegs, pairs)) return;
            if (advancePairCloseOnExitFill(run, leg, updatedLegs, pairs)) return;
            if (run.status() == RunStatus.SQUARING_OFF) {
                boolean allClosed = updatedLegs.stream()
                        .filter(l -> l.status() != LegStatus.FAILED)
                        .allMatch(Leg::isClosed);
                if (allClosed) {
                    completeRun(run, updatedLegs);
                }
            }
        }
    }

    private void handleOrderCancelled(Run run, Leg leg, BrokerOrder order) {
        if (order.isExitOrder() && leg.status() == LegStatus.EXIT_ORDERED) {
            leg.transitionTo(LegStatus.ACTIVE);
            persistLeg(leg);
            runCache.put(run, legRepository.findByRunIdOrderByLegNumber(run.id()),
                    optionPairRepository.findByRunId(run.id()));
            log.info("RunOrchestrator: exit cancelled — leg back to ACTIVE runId={} legId={}",
                    run.id(), leg.id());
        } else if (order.isEntryOrder() && leg.status() == LegStatus.ENTRY_ORDERED) {
            leg.transitionTo(LegStatus.FAILED);
            persistLeg(leg);
            handleOrderFailure(run, order, "Entry order cancelled");
        }
    }

    private void persistOrderAudit(BrokerOrder order) {
        try {
            AuditEvent audit = switch (order.status()) {
                case COMPLETE -> AuditEvent.orderFilled(
                        order.runId(), order.brokerOrderId(),
                        order.instrument().tradingSymbol(),
                        order.filledQuantity(), order.averagePrice());
                case REJECTED -> AuditEvent.orderRejected(
                        order.runId(), order.brokerOrderId(),
                        order.instrument().tradingSymbol(), order.statusMessage());
                default -> AuditEvent.reconciliationEvent(
                        order.runId(),
                        "Order status update: " + order.brokerOrderId() + " → " + order.status(),
                        "INFO",
                        "{\"brokerOrderId\":\"" + order.brokerOrderId()
                        + "\",\"status\":\"" + order.status() + "\"}");
            };
            auditRepository.saveSurvivingRollback(audit);
        } catch (Exception e) {
            log.error("RunOrchestrator: failed to persist order audit for [{}]: {}",
                    order.brokerOrderId(), e.getMessage());
        }
    }

    private void refreshRunCacheFromDb(UUID runId) {
        Run run = runRepository.findById(runId).orElse(null);
        if (run == null) return;
        List<Leg> legs = legRepository.findByRunIdOrderByLegNumber(runId);
        List<OptionPair> pairs = optionPairRepository.findByRunId(runId);

        Map<Instrument, Quote> quotes = new HashMap<>();
        for (Leg leg : legs) {
            quoteCache.get(leg.instrument()).ifPresent(q -> quotes.put(leg.instrument(), q));
        }
        run.updateUnrealisedPnl(calculateUnrealisedPnl(legs, quotes));

        runCache.put(run, legs, pairs);
    }

    // ── Run completion ────────────────────────────────────────────────────

    private void completeRun(Run run, List<Leg> legs) {
        Money exitSpotPrice = legs.stream()
                .map(Leg::exitPrice)
                .filter(Objects::nonNull)
                .findFirst().orElse(Money.ZERO);
        run.recordExit(Instant.now(), exitSpotPrice);
        run.transitionTo(RunStatus.COMPLETED, "ALL_LEGS_CLOSED", "All legs filled and closed");
        persistRunStateTransitions(run);
        tearDownRunRuntime(run.id());

        log.info("RunOrchestrator: run COMPLETED runId={} realisedPnl={}", run.id(), run.realisedPnl());
    }

    private void tearDownRunRuntime(UUID runId) {
        scheduledTaskRepository.cancelByRunId(runId);
        clearPendingOrderWork(runId);
        reconciliationCache.evict(runId);
        haltedRuns.remove(runId);
        subscriptionRegistry.unregister(runId);
        runCache.evict(runId);
        terminateExecutor(runId);
    }

    // ── Sequential order gating ───────────────────────────────────────────

    private boolean hasPendingOrderWork(UUID runId) {
        return pendingRolls.containsKey(runId)
                || pendingPairCloses.containsKey(runId)
                || pendingSquareOffs.containsKey(runId)
                || pendingEntries.containsKey(runId);
    }

    private void clearPendingOrderWork(UUID runId) {
        pendingRolls.remove(runId);
        pendingEntries.remove(runId);
        pendingPairCloses.remove(runId);
        pendingSquareOffs.remove(runId);
    }

    private void beginSequentialEntry(Run run, List<Leg> legs, List<BrokerOrder> orders) {
        List<UUID> legIds = legs.stream().map(Leg::id).toList();
        List<UUID> orderIds = orders.stream().map(BrokerOrder::id).toList();
        pendingEntries.put(run.id(), new PendingEntry(legIds, orderIds, 1));
        placeEntryOrder(run, legs.get(0), orders.get(0));
    }

    private boolean advanceSequentialEntryOnFill(
            Run run, List<Leg> legs, List<OptionPair> pairs, Money avgPrice) {
        PendingEntry pending = pendingEntries.get(run.id());
        if (pending == null) {
            return false;
        }
        int next = pending.nextToPlace();
        if (next < pending.legIds().size()) {
            Leg nextLeg = findLegById(legs, pending.legIds().get(next)).orElse(null);
            BrokerOrder nextOrder = orderRepository.findById(pending.orderIds().get(next)).orElse(null);
            if (nextLeg == null || nextOrder == null) {
                log.warn("RunOrchestrator: sequential entry stalled runId={} missing leg/order at index {}",
                        run.id(), next);
                return true;
            }
            placeEntryOrder(run, nextLeg, nextOrder);
            pendingEntries.put(run.id(), new PendingEntry(
                    pending.legIds(), pending.orderIds(), next + 1));
            return true;
        }
        pendingEntries.remove(run.id());
        activateRunAfterEntry(run, legs, pairs, avgPrice);
        return true;
    }

    private void beginSquareOff(Run run, RunCache.RunSnapshot snapshot) {
        List<PairType> queue = new ArrayList<>();
        for (PairType type : List.of(PairType.CE, PairType.PE)) {
            OptionPair pair = snapshot.pairOfType(type).orElse(null);
            if (pair == null || pair.status() != PairStatus.ACTIVE) {
                continue;
            }
            Leg shortLeg = findLeg(snapshot, pair.shortLegId());
            Leg longLeg = findLeg(snapshot, pair.longLegId());
            boolean hasActive = (shortLeg != null && shortLeg.status() == LegStatus.ACTIVE)
                    || (longLeg != null && longLeg.status() == LegStatus.ACTIVE);
            if (hasActive) {
                queue.add(type);
            }
        }
        if (queue.isEmpty()) {
            completeRun(run, snapshot.legs());
            return;
        }
        pendingSquareOffs.put(run.id(), new PendingSquareOff(queue, 0, PairLegStage.COVER_SHORT));
        placeSquareOffShortExit(run, snapshot, queue.get(0));
    }

    private void placeSquareOffShortExit(Run run, RunCache.RunSnapshot snapshot, PairType pairType) {
        OptionPair pair = snapshot.pairOfType(pairType).orElse(null);
        if (pair == null) {
            return;
        }
        Leg shortLeg = findLeg(snapshot, pair.shortLegId());
        if (shortLeg != null && shortLeg.status() == LegStatus.ACTIVE) {
            placePairExitOrder(run, shortLeg);
            return;
        }
        Leg longLeg = findLeg(snapshot, pair.longLegId());
        if (longLeg != null && longLeg.status() == LegStatus.ACTIVE) {
            PendingSquareOff pending = pendingSquareOffs.get(run.id());
            if (pending != null) {
                pendingSquareOffs.put(run.id(), new PendingSquareOff(
                        pending.pairQueue(), pending.pairIndex(), PairLegStage.COVER_LONG));
            }
            placePairExitOrder(run, longLeg);
        }
    }

    private boolean advanceSquareOffOnExitFill(Run run, Leg leg, List<Leg> legs, List<OptionPair> pairs) {
        PendingSquareOff pending = pendingSquareOffs.get(run.id());
        if (pending == null) {
            return false;
        }
        PairType currentType = pending.pairQueue().get(pending.pairIndex());
        OptionPair pair = pairs.stream().filter(p -> p.pairType() == currentType).findFirst().orElse(null);
        if (pair == null) {
            pendingSquareOffs.remove(run.id());
            return true;
        }

        if (pending.legStage() == PairLegStage.COVER_SHORT
                && leg.id().equals(pair.shortLegId())) {
            Leg longLeg = findLegById(legs, pair.longLegId()).orElse(null);
            if (longLeg != null && longLeg.status() == LegStatus.ACTIVE) {
                pendingSquareOffs.put(run.id(), new PendingSquareOff(
                        pending.pairQueue(), pending.pairIndex(), PairLegStage.COVER_LONG));
                placePairExitOrder(run, longLeg);
            } else {
                advanceSquareOffToNextPair(run, legs, pairs, pending);
            }
            return true;
        }

        if (pending.legStage() == PairLegStage.COVER_LONG
                && leg.id().equals(pair.longLegId())) {
            advanceSquareOffToNextPair(run, legs, pairs, pending);
            return true;
        }

        return false;
    }

    private void advanceSquareOffToNextPair(
            Run run, List<Leg> legs, List<OptionPair> pairs, PendingSquareOff pending) {
        int nextIndex = pending.pairIndex() + 1;
        if (nextIndex < pending.pairQueue().size()) {
            PairType nextType = pending.pairQueue().get(nextIndex);
            pendingSquareOffs.put(run.id(), new PendingSquareOff(
                    pending.pairQueue(), nextIndex, PairLegStage.COVER_SHORT));
            RunCache.RunSnapshot snapshot = new RunCache.RunSnapshot(run, legs, pairs);
            placeSquareOffShortExit(run, snapshot, nextType);
            return;
        }
        pendingSquareOffs.remove(run.id());
        boolean allClosed = legs.stream()
                .filter(l -> l.status() != LegStatus.FAILED)
                .allMatch(Leg::isClosed);
        if (allClosed) {
            completeRun(run, legs);
        }
    }

    private boolean advanceRollCloseOnExitFill(Run run, Leg leg, List<Leg> legs, List<OptionPair> pairs) {
        PendingRoll roll = pendingRolls.get(run.id());
        if (roll == null || roll.stage() != RollStage.CLOSING) {
            return false;
        }

        if (roll.legStage() == PairLegStage.COVER_SHORT
                && leg.id().equals(roll.oldShortLegId())) {
            Leg longLeg = findLegById(legs, roll.oldLongLegId()).orElse(null);
            if (longLeg != null && longLeg.status() == LegStatus.ACTIVE) {
                pendingRolls.put(run.id(), new PendingRoll(
                        roll.pairType(), RollStage.CLOSING, PairLegStage.COVER_LONG,
                        roll.pairId(), roll.oldShortLegId(), roll.oldLongLegId(),
                        roll.newShortLegId(), roll.newLongLegId(), roll.newShortOrderId(),
                        roll.oldShortInstrument()));
                placePairExitOrder(run, longLeg);
            } else {
                startRollOpening(run, legs, pairs, roll);
            }
            return true;
        }

        if (roll.legStage() == PairLegStage.COVER_LONG
                && leg.id().equals(roll.oldLongLegId())) {
            startRollOpening(run, legs, pairs, roll);
            return true;
        }

        return false;
    }

    private boolean advancePairCloseOnExitFill(Run run, Leg leg, List<Leg> legs, List<OptionPair> pairs) {
        PendingPairClose pending = pendingPairCloses.get(run.id());
        if (pending == null) {
            return false;
        }
        OptionPair pair = pairs.stream()
                .filter(p -> p.pairType() == pending.pairType())
                .findFirst().orElse(null);
        if (pair == null) {
            pendingPairCloses.remove(run.id());
            return true;
        }

        if (pending.legStage() == PairLegStage.COVER_SHORT
                && leg.id().equals(pair.shortLegId())) {
            Leg longLeg = findLegById(legs, pair.longLegId()).orElse(null);
            if (longLeg != null && longLeg.status() == LegStatus.ACTIVE) {
                pendingPairCloses.put(run.id(), new PendingPairClose(
                        pending.pairType(), PairLegStage.COVER_LONG));
                placePairExitOrder(run, longLeg);
            } else {
                finalizePairClose(run, legs, pairs, pending.pairType());
            }
            return true;
        }

        if (pending.legStage() == PairLegStage.COVER_LONG
                && leg.id().equals(pair.longLegId())) {
            finalizePairClose(run, legs, pairs, pending.pairType());
            return true;
        }

        return false;
    }

    private boolean advanceRollOpeningOnEntryFill(
            Run run, Leg leg, List<Leg> legs, List<OptionPair> pairs) {
        PendingRoll roll = pendingRolls.get(run.id());
        if (roll == null || roll.stage() != RollStage.OPENING) {
            return false;
        }

        if (roll.legStage() == PairLegStage.OPEN_LONG
                && leg.id().equals(roll.newLongLegId())) {
            Leg shortLeg = findLegById(legs, roll.newShortLegId()).orElse(null);
            BrokerOrder shortOrder = roll.newShortOrderId() != null
                    ? orderRepository.findById(roll.newShortOrderId()).orElse(null)
                    : null;
            if (shortLeg == null || shortOrder == null) {
                log.warn("RunOrchestrator: roll re-entry stalled runId={} missing short leg/order", run.id());
                return true;
            }
            pendingRolls.put(run.id(), new PendingRoll(
                    roll.pairType(), RollStage.OPENING, PairLegStage.OPEN_SHORT,
                    roll.pairId(), roll.oldShortLegId(), roll.oldLongLegId(),
                    roll.newShortLegId(), roll.newLongLegId(), roll.newShortOrderId(),
                    roll.oldShortInstrument()));
            placeEntryOrder(run, shortLeg, shortOrder);
            return true;
        }

        if (roll.legStage() == PairLegStage.OPEN_SHORT
                && leg.id().equals(roll.newShortLegId())) {
            completeRoll(run, pairs, roll);
            return true;
        }

        return false;
    }

    // ── Persistence helpers (delegate to RunPersistenceService for transactional AOP) ──

    private void persistRunAndLegsAndOrders(Run run, List<Leg> legs, List<BrokerOrder> orders) {
        runPersistenceService.persistRunAndLegsAndOrders(run, legs, orders);
    }

    private void persistRunAndLegsPairsAndOrders(
            Run run, List<OptionPair> pairs, List<Leg> legs, List<BrokerOrder> orders) {
        runPersistenceService.persistRunAndLegsPairsAndOrders(run, pairs, legs, orders);
    }

    private void persistRunStateTransitions(Run run) {
        runPersistenceService.persistRunStateTransitions(run);
    }

    private void persistRunOnly(Run run) {
        runPersistenceService.persistRunOnly(run);
    }

    private void persistLeg(Leg leg) {
        runPersistenceService.persistLeg(leg);
    }

    private void persistOrder(BrokerOrder order) {
        try {
            runPersistenceService.persistOrder(order);
        } catch (OptimisticLockingFailureException e) {
            log.warn("RunOrchestrator: optimistic lock on orderId={} — re-reading and retrying once",
                    order.id());
            orderRepository.findById(order.id()).ifPresent(fresh ->
                    order.acknowledgePersistedVersion(fresh.version()));
            runPersistenceService.persistOrder(order);
        }
    }

    private void persistLegAndOrder(Leg leg, BrokerOrder order) {
        runPersistenceService.persistLegAndOrder(leg, order);
    }

    // ── Utility helpers ───────────────────────────────────────────────────

    private StrategyContext buildStrategyContext(RunCache.RunSnapshot snapshot, Map<Instrument, Quote> quotes) {
        Run run = snapshot.run();
        if (isPhaseSpreadRun(run)) {
            Set<PairType> rollsInProgress = new HashSet<>();
            PendingRoll roll = pendingRolls.get(run.id());
            if (roll != null) rollsInProgress.add(roll.pairType());
            return phaseSpreadContextFactory.build(
                    run, snapshot.legs(), snapshot.pairs(), quotes, rollsInProgress);
        }
        return run.toStrategyContext(
                snapshot.legs().stream().map(Leg::instrument).toList(),
                (int) snapshot.openLegCount(),
                (int) snapshot.closedLegCount());
    }

    private void activateRunAfterEntry(Run run, List<Leg> legs, List<OptionPair> pairs, Money fallbackSpot) {
        for (OptionPair pair : pairs) {
            if (pair.status() == PairStatus.PENDING) {
                pair.transitionTo(PairStatus.ACTIVE);
            }
        }
        optionPairRepository.saveAll(pairs);

        Money spotPrice = legs.stream()
                .filter(l -> l.pairRole() == PairRole.SHORT)
                .map(Leg::instrument)
                .map(quoteCache::get)
                .flatMap(Optional::stream)
                .map(Quote::lastTradedPrice)
                .findFirst()
                .orElse(fallbackSpot);
        run.recordEntry(Instant.now(), spotPrice);
        run.transitionTo(RunStatus.ACTIVE, "ALL_ENTRY_FILLS", "All four entry orders filled");
        persistRunStateTransitions(run);
        refreshAllLegSubscriptions(run.id(), legs, pairs);
        runCache.put(run, legs, pairs);
        log.info("RunOrchestrator: runId={} ACTIVE after all entry fills", run.id());
    }

    private void startRollOpening(Run run, List<Leg> legs, List<OptionPair> pairs, PendingRoll roll) {
        OptionPair pair = pairs.stream().filter(p -> p.id().equals(roll.pairId())).findFirst().orElse(null);
        if (pair == null) {
            pendingRolls.remove(run.id());
            return;
        }

        PhaseSpreadConfig config = run.configSnapshot();
        List<SensexOptionInstrument> chain = instrumentMasterService.loadSensexOptions(run.expiryDate());
        PairLegSelection selection = roll.pairType() == PairType.CE
                ? strikeSelectionService.selectCePair(config, chain)
                : strikeSelectionService.selectPePair(config, chain);

        int nextLegNumber = legs.stream().mapToInt(Leg::legNumber).max().orElse(0) + 1;
        RollPairEntryPlanner.Plan plan = rollPairEntryPlanner.plan(run, pair, selection, nextLegNumber);
        Leg newLong = plan.newLegs().get(0);
        Leg newShort = plan.newLegs().get(1);

        pair.updateLegRefs(newShort.id(), newLong.id());
        List<Leg> allLegs = new ArrayList<>(legs);
        allLegs.addAll(plan.newLegs());

        List<BrokerOrder> orders = new ArrayList<>();
        for (int i = 0; i < plan.orderSequence().size(); i++) {
            EnterSpreadAction.LegDefinition def = plan.orderSequence().get(i);
            Leg leg = plan.newLegs().get(i);
            orders.add(BrokerOrder.createPendingPlacement(
                    run.id(), leg.id(), def.instrument(), OrderType.MARKET, ProductType.NRML,
                    def.isBuy() ? TransactionSide.BUY : TransactionSide.SELL,
                    def.quantity(), null, true, false));
        }

        persistRollOpening(run, pair, plan.newLegs(), orders);
        runCache.put(run, allLegs, pairs);

        UUID shortOrderId = orders.get(1).id();
        pendingRolls.put(run.id(), new PendingRoll(
                roll.pairType(), RollStage.OPENING, PairLegStage.OPEN_LONG, roll.pairId(),
                roll.oldShortLegId(), roll.oldLongLegId(),
                newShort.id(), newLong.id(), shortOrderId,
                roll.oldShortInstrument()));

        placeEntryOrder(run, newLong, orders.get(0));
    }

    private void completeRoll(Run run, List<OptionPair> pairs, PendingRoll roll) {
        pendingRolls.remove(run.id());
        PairType phaseOwner = phaseOwnerForRoll(roll.pairType());
        int newPhase = incrementPhaseOwnerAndRefresh(run, roll.pairType());
        log.info("RunOrchestrator: roll complete runId={} rolled={} phaseOwner={} newPhase={}",
                run.id(), roll.pairType(), phaseOwner, newPhase);
    }

    private int incrementPhaseOwnerAndRefresh(Run run, PairType rolledPair) {
        PairType phaseOwner = phaseOwnerForRoll(rolledPair);
        List<OptionPair> pairs = optionPairRepository.findByRunId(run.id());
        OptionPair phasePair = pairs.stream()
                .filter(p -> p.pairType() == phaseOwner)
                .findFirst()
                .orElse(null);
        if (phasePair != null) {
            phasePair.incrementPhase();
            optionPairRepository.save(phasePair);
        }
        List<Leg> legs = legRepository.findByRunIdOrderByLegNumber(run.id());
        pairs = optionPairRepository.findByRunId(run.id());
        refreshAllLegSubscriptions(run.id(), legs, pairs);
        runCache.put(run, legs, pairs);
        return phasePair != null ? phasePair.phase() : -1;
    }

    /** Cross-side rolls: PE leg roll increments CE phase; CE leg roll increments PE phase. */
    private PairType phaseOwnerForRoll(PairType rolledPair) {
        return rolledPair == PairType.PE ? PairType.CE : PairType.PE;
    }

    private void finalizePairClose(Run run, List<Leg> legs, List<OptionPair> pairs, PairType pairType) {
        OptionPair pair = pairs.stream().filter(p -> p.pairType() == pairType).findFirst().orElse(null);
        if (pair == null) {
            pendingPairCloses.remove(run.id());
            return;
        }

        Leg shortLeg = findLegById(legs, pair.shortLegId()).orElse(null);
        Leg longLeg = findLegById(legs, pair.longLegId()).orElse(null);
        boolean shortDone = shortLeg == null || shortLeg.isClosed();
        boolean longDone = longLeg == null || longLeg.isClosed();
        if (!shortDone || !longDone) {
            return;
        }

        pair.transitionTo(PairStatus.FINAL_CLOSED);
        optionPairRepository.save(pair);
        pendingPairCloses.remove(run.id());

        pairs = optionPairRepository.findByRunId(run.id());
        refreshAllLegSubscriptions(run.id(), legs, pairs);
        runCache.put(run, legs, pairs);
        log.info("RunOrchestrator: pair {} FINAL_CLOSED runId={}", pairType, run.id());
    }

    private void refreshAllLegSubscriptions(UUID runId, List<Leg> legs, List<OptionPair> pairs) {
        Set<Instrument> instruments = new HashSet<>();
        for (OptionPair pair : pairs) {
            if (pair.status() == PairStatus.ACTIVE) {
                findLegById(legs, pair.shortLegId())
                        .ifPresent(l -> instruments.add(l.instrument()));
                findLegById(legs, pair.longLegId())
                        .ifPresent(l -> instruments.add(l.instrument()));
            }
        }
        if (!instruments.isEmpty()) {
            subscriptionRegistry.register(runId, instruments);
        }
    }

    private Leg findLeg(RunCache.RunSnapshot snapshot, UUID legId) {
        return findLegById(snapshot.legs(), legId).orElse(null);
    }

    private Optional<Leg> findLegById(List<Leg> legs, UUID legId) {
        return legs.stream().filter(l -> l.id().equals(legId)).findFirst();
    }

    private boolean isPhaseSpreadRun(Run run) {
        return StrategyNames.isPhaseSpread(run.strategyName());
    }

    private ProductType productTypeFor(Run run) {
        return isPhaseSpreadRun(run) ? ProductType.NRML : ProductType.MIS;
    }

    private void persistRollOpening(Run run, OptionPair pair, List<Leg> newLegs, List<BrokerOrder> orders) {
        runPersistenceService.persistRollOpening(run, pair, newLegs, orders);
    }

    private void persistPair(OptionPair pair) {
        runPersistenceService.persistPair(pair);
    }

    private Money calculateUnrealisedPnl(List<Leg> legs, Map<Instrument, Quote> quotes) {
        Money total = Money.ZERO;
        for (Leg leg : legs) {
            if (!leg.isOpen()) continue;
            Quote q = quotes.get(leg.instrument());
            if (q == null) continue;
            total = total.add(leg.calculatePnl(q.lastTradedPrice()));
        }
        return total;
    }

    private ExecutorService executorFor(UUID runId) {
        return runExecutors.computeIfAbsent(runId,
                id -> Executors.newSingleThreadExecutor(r -> {
                    Thread t = new Thread(r, "run-executor-" + id.toString().substring(0, 8));
                    t.setDaemon(true);
                    return t;
                }));
    }

    private void terminateExecutor(UUID runId) {
        ExecutorService exec = runExecutors.remove(runId);
        if (exec != null) exec.shutdown();
        evalCoalescers.remove(runId);
        reconciliationInFlight.remove(runId);
        pendingReconciliationTriggers.remove(runId);
        lastOrderPlacementAt.remove(runId);
        consecutiveMismatchCounts.remove(runId);
    }

    /**
     * Build a unique, alphanumeric client tag for idempotency (Kite max 20 chars).
     * Uses the first 20 hex chars of the order UUID.
     */
    private String buildClientTag(UUID orderId) {
        return ClientOrderTag.fromOrderId(orderId);
    }

    private Money parseMoney(String value) {
        if (value == null || value.isBlank()) return Money.ZERO;
        try {
            return Money.of(new java.math.BigDecimal(value));
        } catch (NumberFormatException e) {
            return Money.ZERO;
        }
    }
}
