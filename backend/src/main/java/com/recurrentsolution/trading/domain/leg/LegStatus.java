package com.recurrentsolution.trading.domain.leg;

/**
 * Lifecycle states of a trade Leg.
 *
 * <h2>State Machine</h2>
 * <pre>
 *   PENDING
 *     │
 *     │  (entry order placed)
 *     ▼
 *   ENTRY_ORDERED
 *     │
 *     │  (entry order filled)
 *     ▼
 *   ACTIVE ──────────────────────────┐
 *     │                               │  (order placement fails)
 *     │  (exit order placed)          ▼
 *     ▼                            FAILED
 *   EXIT_ORDERED
 *     │
 *     │  (exit order filled)
 *     ▼
 *   CLOSED
 * </pre>
 *
 * <h2>Database Contract</h2>
 * Every value here matches the {@code leg_status_check} CHECK constraint
 * in migration {@code V5__create_leg.sql}.
 * Terminal states: {@code CLOSED}, {@code FAILED}.
 *
 * <h2>Reconciliation use</h2>
 * During reconciliation, the application compares {@code leg.status}
 * against the broker's order fill status. Any mismatch triggers a recovery action.
 */
public enum LegStatus {

    /**
     * Leg is defined but no entry order has been placed yet.
     * This is the initial state for all legs when a run is created.
     */
    PENDING,

    /**
     * Entry order has been submitted to the broker.
     * Waiting for fill confirmation.
     */
    ENTRY_ORDERED,

    /**
     * Entry order is filled. This leg is now an open position.
     * P&L is being tracked against the live quote.
     */
    ACTIVE,

    /**
     * Exit (square-off) order has been submitted to the broker.
     * Waiting for fill confirmation.
     */
    EXIT_ORDERED,

    /**
     * Exit order is filled. Position is closed.
     * {@code leg_pnl} has been computed and persisted.
     * Terminal state.
     */
    CLOSED,

    /**
     * An order for this leg was rejected or placement failed.
     * The RunOrchestrator transitions the run to RECOVERY_PENDING.
     * Terminal state — recovery creates a new order if needed.
     */
    FAILED;

    /** Returns true if this leg has an open position (is in the market). */
    public boolean isOpen() {
        return this == ACTIVE || this == EXIT_ORDERED;
    }

    /** Returns true if this leg is in a terminal state. */
    public boolean isTerminal() {
        return this == CLOSED || this == FAILED;
    }

    /** Returns true if this leg is waiting for any broker confirmation. */
    public boolean isAwaitingFill() {
        return this == ENTRY_ORDERED || this == EXIT_ORDERED;
    }
}
