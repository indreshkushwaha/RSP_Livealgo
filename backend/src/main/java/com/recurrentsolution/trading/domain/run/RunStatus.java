package com.recurrentsolution.trading.domain.run;

import java.util.List;

/**
 * Lifecycle states of a trading Run.
 *
 * <h2>State Machine</h2>
 * <pre>
 *   AWAITING_ENTRY
 *       │
 *       │  (strategy says: enter now)
 *       ▼
 *     ACTIVE ──────────────────────────────────────────────┐
 *       │                                                   │
 *       │  (P&L breaches limit OR                          │  (order fails)
 *       │   manual square-off)                             ▼
 *       ▼                                          RECOVERY_PENDING
 *   SQUARING_OFF                                          │
 *       │                                                   │  (recovery succeeds)
 *       │  (all legs closed)                               ▼
 *       ▼                                              DEGRADED
 *   COMPLETED                                              │
 *                                                          │  (unresolvable)
 *                                                          ▼
 *                                             MANUAL_INTERVENTION_REQUIRED
 * </pre>
 *
 * <h2>Database Contract</h2>
 * Every value name here must match the {@code run_status_check} CHECK constraint
 * in migration {@code V3__create_run.sql}. If you add a new status, also update:
 * <ol>
 *   <li>The migration (V3 CHECK constraint OR a new migration to add the value)</li>
 *   <li>The RunOrchestrator transition table</li>
 *   <li>Frontend status badge colours</li>
 * </ol>
 *
 * <h2>Architecture note</h2>
 * This enum is in the {@code domain} layer. It has ZERO Spring or JPA imports.
 * JPA maps it via {@code @Enumerated(EnumType.STRING)} in the infrastructure layer.
 */
public enum RunStatus {

    /**
     * Run has been created but starts in future. Waiting for scheduling triggers to start.
     */
    SCHEDULED,

    /**
     * Entry scheduled time reached. Placement of entry orders is in progress.
     */
    ENTRY_IN_PROGRESS,

    /**
     * Run has been created. Waiting for market conditions to trigger entry.
     * Legs are defined but no orders have been placed.
     */
    AWAITING_ENTRY,

    /**
     * Entry orders have been filled. All legs are open positions.
     * The strategy is being evaluated on every tick.
     */
    ACTIVE,

    /**
     * Square-off is in progress. Exit orders have been submitted
     * but not all legs have confirmed fills yet.
     */
    SQUARING_OFF,

    /**
     * All legs have been closed. Run is finished normally.
     * Terminal state — no transitions out of COMPLETED.
     */
    COMPLETED,

    /**
     * An order failed mid-execution. The system is attempting automated recovery.
     * The RunOrchestrator pauses tick evaluation while recovery is active.
     */
    RECOVERY_PENDING,

    /**
     * Automated recovery has failed or the run is in a partially-closed state
     * that the system cannot automatically resolve.
     * Human review is strongly recommended.
     */
    DEGRADED,

    /**
     * The run has reached a state requiring explicit human action before it can proceed.
     * The system will NOT attempt any automated actions while in this state.
     * Examples: partial fills on both sides, stuck orders, broker API outage.
     */
    MANUAL_INTERVENTION_REQUIRED;

    /** Returns true if this is a terminal state (no further transitions possible automatically). */
    public boolean isTerminal() {
        return this == COMPLETED;
    }

    /** Returns true if the system considers this run "live" — tick evaluation is active. */
    public boolean isActive() {
        return this == ACTIVE;
    }

    /** Returns true if the run is in any kind of failure/degraded state. */
    public boolean isFailureState() {
        return this == RECOVERY_PENDING || this == DEGRADED || this == MANUAL_INTERVENTION_REQUIRED;
    }

    /** Returns true if the run can be operated on by the RunOrchestrator normally. */
    public boolean isOperational() {
        return this == AWAITING_ENTRY || this == ACTIVE || this == SQUARING_OFF || this == ENTRY_IN_PROGRESS;
    }

    /** Statuses loaded into cache at startup and eligible for periodic reconciliation. */
    public static List<RunStatus> liveStatuses() {
        return List.of(
                SCHEDULED, ENTRY_IN_PROGRESS, AWAITING_ENTRY,
                ACTIVE, SQUARING_OFF, RECOVERY_PENDING, DEGRADED);
    }
}
