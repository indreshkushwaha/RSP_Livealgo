package com.recurrentsolution.trading.domain.run;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.strategy.StrategyContext;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import com.recurrentsolution.trading.shared.exception.InvalidStateTransitionException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * Run — the aggregate root of the trading domain.
 *
 * <h2>What is a Run?</h2>
 * A Run is one execution of a trading strategy from start to finish.
 * Example: "Execute Nifty ATM Short Straddle expiring 2024-06-13, with
 * ₹15,000 max loss limit, 1 lot."
 *
 * <h2>Single Writer Principle</h2>
 * The {@code RunOrchestrator} is the ONLY component that may call
 * mutating methods on a Run. No use case, no REST controller, no
 * scheduled job may mutate a Run directly. All mutations flow through
 * the orchestrator.
 *
 * <h2>State machine</h2>
 * <pre>
 *   AWAITING_ENTRY
 *       │ (strategy returns EnterSpreadAction)
 *       ▼
 *     ACTIVE ──────────────────────────────────┐
 *       │                                      │ (order fails)
 *       │ (PnL breaches limit OR               ▼
 *       │  strategy returns SquareOffAction)  RECOVERY_PENDING
 *       ▼                                      │
 *   SQUARING_OFF                               │ (recovery fails)
 *       │                                      ▼
 *       │ (all legs closed)               DEGRADED
 *       ▼                                      │
 *   COMPLETED                                  │ (unresolvable)
 *                                              ▼
 *                               MANUAL_INTERVENTION_REQUIRED
 * </pre>
 *
 * <h2>Architecture note</h2>
 * Pure Java domain object — ZERO Spring/JPA annotations.
 * JPA mapping is performed by {@code RunJpaEntity} in the
 * {@code infrastructure.persistence} layer.
 */
public class Run {

    // ── Allowed state transitions (the state machine) ─────────────────────
    private static final Map<RunStatus, Set<RunStatus>> VALID_TRANSITIONS = Map.of(
        RunStatus.SCHEDULED,                   EnumSet.of(RunStatus.ENTRY_IN_PROGRESS),
        RunStatus.ENTRY_IN_PROGRESS,           EnumSet.of(
                RunStatus.ACTIVE, RunStatus.RECOVERY_PENDING, RunStatus.MANUAL_INTERVENTION_REQUIRED),
        RunStatus.AWAITING_ENTRY,              EnumSet.of(RunStatus.ACTIVE),
        RunStatus.ACTIVE,                      EnumSet.of(RunStatus.SQUARING_OFF, RunStatus.RECOVERY_PENDING),
        RunStatus.SQUARING_OFF,                EnumSet.of(RunStatus.COMPLETED, RunStatus.RECOVERY_PENDING),
        RunStatus.RECOVERY_PENDING,            EnumSet.of(RunStatus.ACTIVE, RunStatus.DEGRADED, RunStatus.SQUARING_OFF),
        RunStatus.DEGRADED,                    EnumSet.of(RunStatus.MANUAL_INTERVENTION_REQUIRED, RunStatus.SQUARING_OFF),
        RunStatus.MANUAL_INTERVENTION_REQUIRED, EnumSet.of(RunStatus.SQUARING_OFF),
        RunStatus.COMPLETED,                   Collections.emptySet()
    );

    // ── Identity ──────────────────────────────────────────────────────────
    private final UUID   id;
    private final String strategyName;
    private final String targetInstrument;
    private final LocalDate expiryDate;

    // ── Risk parameters (immutable after creation) ────────────────────────
    private final Money maxLossLimit;
    private final int   lotSize;
    private final int   quantityPerLot;
    private final Money margin;

    // ── Configuration Snapshots (frozen at creation) ──────────────────────
    private final UUID configSnapshotId;
    private final PhaseSpreadConfig configSnapshot;

    // ── Mutable state ─────────────────────────────────────────────────────
    private RunStatus status;
    private Money     realisedPnl;
    private Money     unrealisedPnl;
    private Money     totalCharges;

    // ── Entry / exit snapshots ────────────────────────────────────────────
    private Instant entryAt;
    private Instant exitAt;
    private Money   entrySpotPrice;
    private Money   exitSpotPrice;

    // ── Session linkage ───────────────────────────────────────────────────
    private UUID brokerSessionId;

    // ── Failure context ───────────────────────────────────────────────────
    private String  failureReason;
    private int     recoveryAttempts;

    // ── Optimistic locking ────────────────────────────────────────────────
    private long version;

    // ── Audit ─────────────────────────────────────────────────────────────
    private final Instant createdAt;
    private Instant       updatedAt;
    private final String  createdBy;

    // ── Transition history (collected during a single orchestration cycle) ─
    /** New RunState records created during this cycle, pending persistence. */
    private final List<RunState> pendingStateTransitions = new ArrayList<>();

    // ── Private constructor — use factory methods ─────────────────────────
    private Run(
            UUID id,
            String strategyName,
            String targetInstrument,
            LocalDate expiryDate,
            Money maxLossLimit,
            int lotSize,
            int quantityPerLot,
            Money margin,
            RunStatus status,
            Money realisedPnl,
            Money unrealisedPnl,
            Money totalCharges,
            Instant entryAt,
            Instant exitAt,
            Money entrySpotPrice,
            Money exitSpotPrice,
            UUID brokerSessionId,
            String failureReason,
            int recoveryAttempts,
            long version,
            Instant createdAt,
            Instant updatedAt,
            String createdBy,
            UUID configSnapshotId,
            PhaseSpreadConfig configSnapshot) {
        this.id               = Objects.requireNonNull(id);
        this.strategyName     = Objects.requireNonNull(strategyName);
        this.targetInstrument = Objects.requireNonNull(targetInstrument);
        this.expiryDate       = Objects.requireNonNull(expiryDate);
        this.maxLossLimit     = Objects.requireNonNull(maxLossLimit);
        this.lotSize          = lotSize;
        this.quantityPerLot   = quantityPerLot;
        this.margin           = margin;
        this.status           = Objects.requireNonNull(status);
        this.realisedPnl      = realisedPnl;
        this.unrealisedPnl    = unrealisedPnl;
        this.totalCharges     = totalCharges;
        this.entryAt          = entryAt;
        this.exitAt           = exitAt;
        this.entrySpotPrice   = entrySpotPrice;
        this.exitSpotPrice    = exitSpotPrice;
        this.brokerSessionId  = brokerSessionId;
        this.failureReason    = failureReason;
        this.recoveryAttempts = recoveryAttempts;
        this.version          = version;
        this.createdAt        = Objects.requireNonNull(createdAt);
        this.updatedAt        = Objects.requireNonNull(updatedAt);
        this.createdBy        = Objects.requireNonNull(createdBy);
        this.configSnapshotId = configSnapshotId;
        this.configSnapshot   = configSnapshot;
    }

    // ── Factory: create a brand-new Run ───────────────────────────────────

    /**
     * Create a new Run in AWAITING_ENTRY state.
     * Called by the CreateRunUseCase, never by the orchestrator.
     */
    public static Run create(
            String strategyName,
            String targetInstrument,
            LocalDate expiryDate,
            Money maxLossLimit,
            int lotSize,
            int quantityPerLot,
            String createdBy) {
        return create(strategyName, targetInstrument, expiryDate, maxLossLimit, lotSize, quantityPerLot, null, createdBy);
    }

    /**
     * Create a new Run in AWAITING_ENTRY state.
     * Called by the CreateRunUseCase, never by the orchestrator.
     *
     * @param margin optional margin blocked for this run (nullable); if present, must be positive.
     */
    public static Run create(
            String strategyName,
            String targetInstrument,
            LocalDate expiryDate,
            Money maxLossLimit,
            int lotSize,
            int quantityPerLot,
            Money margin,
            String createdBy) {
        Objects.requireNonNull(strategyName,     "strategyName must not be null");
        Objects.requireNonNull(targetInstrument, "targetInstrument must not be null");
        Objects.requireNonNull(expiryDate,       "expiryDate must not be null");
        Objects.requireNonNull(maxLossLimit,     "maxLossLimit must not be null");
        Objects.requireNonNull(createdBy,        "createdBy must not be null");
        if (!maxLossLimit.isPositive()) {
            throw new IllegalArgumentException("maxLossLimit must be positive, got: " + maxLossLimit);
        }
        if (lotSize <= 0)          throw new IllegalArgumentException("lotSize must be > 0");
        if (quantityPerLot <= 0)   throw new IllegalArgumentException("quantityPerLot must be > 0");
        if (margin != null && !margin.isPositive()) {
            throw new IllegalArgumentException("margin must be positive, got: " + margin);
        }

        Instant now = Instant.now();
        Run run = new Run(
            UUID.randomUUID(),
            strategyName.strip(),
            targetInstrument.strip().toUpperCase(),
            expiryDate,
            maxLossLimit,
            lotSize,
            quantityPerLot,
            margin,
            RunStatus.AWAITING_ENTRY,
            Money.ZERO, Money.ZERO, Money.ZERO,
            null, null, null, null, null, null, 0, 0L,
            now, now, createdBy,
            null, null
        );
        // Record the initial state entry
        run.pendingStateTransitions.add(RunState.initial(run.id, now));
        return run;
    }

    /**
     * Create a new Run in SCHEDULED state.
     */
    public static Run createScheduled(
            String strategyName,
            String targetInstrument,
            LocalDate expiryDate,
            Money maxLossLimit,
            int lotSize,
            int quantityPerLot,
            UUID configSnapshotId,
            PhaseSpreadConfig configSnapshot,
            String createdBy) {
        return createScheduled(strategyName, targetInstrument, expiryDate, maxLossLimit, lotSize, quantityPerLot,
            null, configSnapshotId, configSnapshot, createdBy);
    }

    /**
     * Create a new Run in SCHEDULED state.
     *
     * @param margin optional margin blocked for this run (nullable); if present, must be positive.
     */
    public static Run createScheduled(
            String strategyName,
            String targetInstrument,
            LocalDate expiryDate,
            Money maxLossLimit,
            int lotSize,
            int quantityPerLot,
            Money margin,
            UUID configSnapshotId,
            PhaseSpreadConfig configSnapshot,
            String createdBy) {
        Objects.requireNonNull(strategyName,     "strategyName must not be null");
        Objects.requireNonNull(targetInstrument, "targetInstrument must not be null");
        Objects.requireNonNull(expiryDate,       "expiryDate must not be null");
        Objects.requireNonNull(maxLossLimit,     "maxLossLimit must not be null");
        Objects.requireNonNull(createdBy,        "createdBy must not be null");
        if (!maxLossLimit.isPositive()) {
            throw new IllegalArgumentException("maxLossLimit must be positive, got: " + maxLossLimit);
        }
        if (lotSize <= 0)          throw new IllegalArgumentException("lotSize must be > 0");
        if (quantityPerLot <= 0)   throw new IllegalArgumentException("quantityPerLot must be > 0");
        if (margin != null && !margin.isPositive()) {
            throw new IllegalArgumentException("margin must be positive, got: " + margin);
        }

        Instant now = Instant.now();
        Run run = new Run(
            UUID.randomUUID(),
            strategyName.strip(),
            targetInstrument.strip().toUpperCase(),
            expiryDate,
            maxLossLimit,
            lotSize,
            quantityPerLot,
            margin,
            RunStatus.SCHEDULED,
            Money.ZERO, Money.ZERO, Money.ZERO,
            null, null, null, null, null, null, 0, 0L,
            now, now, createdBy,
            configSnapshotId, configSnapshot
        );
        // Record the initial state entry
        run.pendingStateTransitions.add(RunState.initialScheduled(run.id, now));
        return run;
    }

    /**
     * Reconstitute a Run from persistent storage.
     * Only called by the JPA adapter — not by domain or application code.
     */
    public static Run reconstitute(
            UUID id,
            String strategyName,
            String targetInstrument,
            LocalDate expiryDate,
            Money maxLossLimit,
            int lotSize,
            int quantityPerLot,
            RunStatus status,
            Money realisedPnl,
            Money unrealisedPnl,
            Money totalCharges,
            Instant entryAt,
            Instant exitAt,
            Money entrySpotPrice,
            Money exitSpotPrice,
            UUID brokerSessionId,
            String failureReason,
            int recoveryAttempts,
            long version,
            Instant createdAt,
            Instant updatedAt,
            String createdBy,
            UUID configSnapshotId,
            PhaseSpreadConfig configSnapshot) {
        return reconstitute(id, strategyName, targetInstrument, expiryDate,
                maxLossLimit, lotSize, quantityPerLot, null, status,
                realisedPnl, unrealisedPnl, totalCharges,
                entryAt, exitAt, entrySpotPrice, exitSpotPrice,
                brokerSessionId, failureReason, recoveryAttempts,
                version, createdAt, updatedAt, createdBy,
                configSnapshotId, configSnapshot);
    }

    /**
     * Reconstitute a Run from persistent storage.
     * Only called by the JPA adapter — not by domain or application code.
     */
    public static Run reconstitute(
            UUID id,
            String strategyName,
            String targetInstrument,
            LocalDate expiryDate,
            Money maxLossLimit,
            int lotSize,
            int quantityPerLot,
            Money margin,
            RunStatus status,
            Money realisedPnl,
            Money unrealisedPnl,
            Money totalCharges,
            Instant entryAt,
            Instant exitAt,
            Money entrySpotPrice,
            Money exitSpotPrice,
            UUID brokerSessionId,
            String failureReason,
            int recoveryAttempts,
            long version,
            Instant createdAt,
            Instant updatedAt,
            String createdBy,
            UUID configSnapshotId,
            PhaseSpreadConfig configSnapshot) {
        return new Run(id, strategyName, targetInstrument, expiryDate,
                maxLossLimit, lotSize, quantityPerLot, margin, status,
                realisedPnl, unrealisedPnl, totalCharges,
                entryAt, exitAt, entrySpotPrice, exitSpotPrice,
                brokerSessionId, failureReason, recoveryAttempts,
                version, createdAt, updatedAt, createdBy,
                configSnapshotId, configSnapshot);
    }

    // ── Business methods — called by RunOrchestrator only ─────────────────

    /**
     * Transition the Run to a new status.
     *
     * <p>Validates the transition against the state machine. If the transition
     * is not allowed, throws {@link InvalidStateTransitionException}. On success,
     * adds a new {@link RunState} to {@link #pendingStateTransitions()}.</p>
     *
     * @param to            the target status
     * @param triggerSource what initiated this transition (e.g. "TICK_EVALUATION")
     * @param contextNote   human-readable reason (stored in run_state.context_note)
     */
    public void transitionTo(RunStatus to, String triggerSource, String contextNote) {
        Set<RunStatus> allowed = VALID_TRANSITIONS.getOrDefault(this.status, EnumSet.noneOf(RunStatus.class));
        if (!allowed.contains(to)) {
            throw new InvalidStateTransitionException(
                "Run " + id + ": invalid transition " + this.status + " → " + to
                + ". Allowed targets: " + allowed
            );
        }
        RunStatus from = this.status;
        this.status    = to;
        this.updatedAt = Instant.now();
        this.pendingStateTransitions.add(
            RunState.transition(this.id, from, to, triggerSource, contextNote, totalPnl(), Instant.now())
        );
    }

    /**
     * Update unrealised P&L from the latest market quotes.
     * Called on every tick by the RunOrchestrator.
     * This method is intentionally lightweight — no validation beyond null check.
     */
    public void updateUnrealisedPnl(Money unrealisedPnl) {
        this.unrealisedPnl = Objects.requireNonNull(unrealisedPnl);
        this.updatedAt     = Instant.now();
    }

    /**
     * Increase realised P&L when a leg is closed.
     * Called by the orchestrator when a fill callback confirms a leg is CLOSED.
     *
     * @param legPnl the net P&L for the closed leg (can be negative for a losing trade)
     */
    public void addRealisedPnl(Money legPnl) {
        this.realisedPnl = this.realisedPnl.add(Objects.requireNonNull(legPnl));
        this.updatedAt   = Instant.now();
    }

    /**
     * Add brokerage, STT, and other charges to the running total.
     * Charges are always positive (they reduce net P&L).
     */
    public void addCharge(Money charge) {
        Objects.requireNonNull(charge);
        if (charge.isNegative()) throw new IllegalArgumentException("Charge must not be negative: " + charge);
        this.totalCharges = this.totalCharges.add(charge);
        this.updatedAt    = Instant.now();
    }

    /**
     * Record when the first leg entry was confirmed.
     * Called by the orchestrator when the run transitions AWAITING_ENTRY → ACTIVE.
     */
    public void recordEntry(Instant at, Money spotPrice) {
        this.entryAt        = Objects.requireNonNull(at);
        this.entrySpotPrice = spotPrice;
        this.updatedAt      = Instant.now();
    }

    /**
     * Record when the last leg exit was confirmed.
     * Called by the orchestrator when the run transitions SQUARING_OFF → COMPLETED.
     */
    public void recordExit(Instant at, Money spotPrice) {
        this.exitAt        = Objects.requireNonNull(at);
        this.exitSpotPrice = spotPrice;
        this.unrealisedPnl = Money.ZERO;
        this.updatedAt     = Instant.now();
    }

    /**
     * Administratively mark the run as completed, bypassing the normal state machine.
     * Used when a user force-completes a stuck or unwanted run without broker exit orders.
     */
    public void forceComplete(Instant at, String initiatedBy, String reason) {
        Objects.requireNonNull(at, "at must not be null");
        if (this.status == RunStatus.COMPLETED) {
            throw new InvalidStateTransitionException(
                "Run " + id + " is already COMPLETED"
            );
        }
        RunStatus from = this.status;
        this.status    = RunStatus.COMPLETED;
        this.exitAt    = at;
        this.exitSpotPrice = Money.ZERO;
        // Positions are no longer tracked (cleared manually at the broker) — drop stale
        // mark-to-market so the recorded netPnl reflects only realised P&L (− charges).
        this.unrealisedPnl = Money.ZERO;
        this.updatedAt = Instant.now();
        this.pendingStateTransitions.add(
            RunState.transition(this.id, from, RunStatus.COMPLETED,
                "MANUAL_FORCE_COMPLETE",
                "Force-completed by " + initiatedBy + ": " + reason,
                totalPnl(), at)
        );
    }

    /**
     * Record a recovery attempt. Increments the counter and sets the failure reason.
     */
    public void recordRecoveryAttempt(String reason) {
        this.recoveryAttempts++;
        this.failureReason = reason;
        this.updatedAt     = Instant.now();
    }

    /**
     * Record why scheduled or immediate entry could not proceed. Does not increment recovery attempts.
     */
    public void recordEntryFailure(String reason) {
        this.failureReason = Objects.requireNonNull(reason, "reason must not be null");
        this.updatedAt     = Instant.now();
    }

    /**
     * Link this run to the active broker session at the time of its first order.
     */
    public void linkBrokerSession(UUID sessionId) {
        this.brokerSessionId = sessionId;
        this.updatedAt       = Instant.now();
    }

    // ── Computed / derived ────────────────────────────────────────────────

    /** Convenience: unrealised + realised. Does not include charges. */
    public Money totalPnl() {
        return realisedPnl.add(unrealisedPnl);
    }

    /** Net P&L after charges: (realised + unrealised) - totalCharges. */
    public Money netPnl() {
        return totalPnl().subtract(totalCharges);
    }

    /** Returns true when P&L has breached the max loss limit. */
    public boolean isMaxLossBreached() {
        return netPnl().isLessThan(maxLossLimit.negate());
    }

    /** Total quantity for one leg: lot_size × quantity_per_lot. */
    public int totalQuantity() {
        return lotSize * quantityPerLot;
    }

    // ── StrategyContext view ──────────────────────────────────────────────

    /**
     * Produce a read-only {@link StrategyContext} view of this Run for strategy evaluation.
     *
     * <p>This is called by the RunOrchestrator before invoking
     * {@code strategy.evaluate()}. All data is read eagerly here —
     * the strategy never accesses the Run object directly.</p>
     *
     * @param instruments  the instruments currently subscribed for this run's legs
     * @param openLegCount  number of legs currently in ACTIVE state
     * @param closedLegCount number of legs currently in CLOSED state
     */
    public StrategyContext toStrategyContext(
            List<Instrument> instruments,
            int openLegCount,
            int closedLegCount) {
        // Snapshot all values at the moment of context creation
        final UUID            ctxId              = this.id;
        final RunStatus       ctxStatus          = this.status;
        final String          ctxTarget          = this.targetInstrument;
        final LocalDate       ctxExpiry          = this.expiryDate;
        final int             ctxQty             = this.totalQuantity();
        final Money           ctxMaxLoss         = this.maxLossLimit;
        final Money           ctxUnrealised      = this.unrealisedPnl;
        final Money           ctxRealised        = this.realisedPnl;
        final List<Instrument> ctxInstruments    = List.copyOf(instruments);
        final int             ctxOpenLegs        = openLegCount;
        final int             ctxClosedLegs      = closedLegCount;

        return new StrategyContext() {
            @Override public UUID        runId()                 { return ctxId;          }
            @Override public RunStatus   status()                { return ctxStatus;      }
            @Override public String      targetInstrument()      { return ctxTarget;      }
            @Override public LocalDate   expiryDate()            { return ctxExpiry;      }
            @Override public int         totalQuantity()         { return ctxQty;         }
            @Override public Money       maxLossLimit()          { return ctxMaxLoss;     }
            @Override public Money       unrealisedPnl()         { return ctxUnrealised;  }
            @Override public Money       realisedPnl()           { return ctxRealised;    }
            @Override public List<Instrument> subscribedInstruments() { return ctxInstruments; }
            @Override public int         openLegCount()          { return ctxOpenLegs;    }
            @Override public int         closedLegCount()        { return ctxClosedLegs;  }
        };
    }

    // ── Pending events (collected by orchestrator after each cycle) ───────

    /**
     * Returns new RunState records that have been created during this cycle.
     * The RunOrchestrator drains this list and persists the states in the same transaction.
     * Returns an unmodifiable view — drain via {@link #drainPendingStateTransitions()}.
     */
    public List<RunState> pendingStateTransitions() {
        return Collections.unmodifiableList(pendingStateTransitions);
    }

    /**
     * Removes and returns all pending state transitions.
     * Called by the RunOrchestrator after persisting them.
     */
    public List<RunState> drainPendingStateTransitions() {
        List<RunState> drained = new ArrayList<>(pendingStateTransitions);
        pendingStateTransitions.clear();
        return drained;
    }

    // ── Getters (read-only, no setters — mutations go through business methods) ──

    public UUID        id()               { return id;               }
    public String      strategyName()     { return strategyName;     }
    public String      targetInstrument() { return targetInstrument; }
    public LocalDate   expiryDate()       { return expiryDate;       }
    public Money       maxLossLimit()     { return maxLossLimit;     }
    public int         lotSize()          { return lotSize;           }
    public int         quantityPerLot()   { return quantityPerLot;   }
    public Money       margin()           { return margin;           }
    public RunStatus   status()           { return status;           }
    public Money       realisedPnl()      { return realisedPnl;      }
    public Money       unrealisedPnl()    { return unrealisedPnl;    }
    public Money       totalCharges()     { return totalCharges;     }
    public Instant     entryAt()          { return entryAt;          }
    public Instant     exitAt()           { return exitAt;           }
    public Money       entrySpotPrice()   { return entrySpotPrice;   }
    public Money       exitSpotPrice()    { return exitSpotPrice;    }
    public UUID        brokerSessionId()  { return brokerSessionId;  }
    public String      failureReason()    { return failureReason;    }
    public int         recoveryAttempts() { return recoveryAttempts; }
    public long        version()          { return version;          }

    /**
     * Updates the in-memory optimistic-lock version after a successful DB save.
     * The orchestrator must call this (via persistence helpers) so subsequent saves
     * in the same request cycle do not fail with StaleObjectStateException.
     */
    public void acknowledgePersistedVersion(long persistedVersion) {
        this.version = persistedVersion;
    }
    public Instant     createdAt()        { return createdAt;        }
    public Instant     updatedAt()        { return updatedAt;        }
    public String      createdBy()        { return createdBy;        }
    public UUID        configSnapshotId() { return configSnapshotId; }
    public PhaseSpreadConfig configSnapshot() { return configSnapshot; }

    // ── Object contract ───────────────────────────────────────────────────

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Run run)) return false;
        return Objects.equals(id, run.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "Run{id=" + id + " strategy=" + strategyName + " status=" + status + " pnl=" + netPnl() + "}";
    }
}
