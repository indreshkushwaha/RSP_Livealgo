package com.recurrentsolution.trading.domain.run;

import com.recurrentsolution.trading.domain.common.Money;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * RunState — an immutable record of a single status transition in a Run's lifecycle.
 *
 * <h2>Why this exists alongside run.status</h2>
 * {@code run.status} is the current snapshot — what state the run is in RIGHT NOW.
 * {@code run_state} rows are the full history — every transition that has ever occurred,
 * with timestamps, the trigger source, and a P&L snapshot at the moment of the transition.
 *
 * <p>This history is critical for:</p>
 * <ul>
 *   <li>Post-mortem analysis: "Why did this run go to DEGRADED at 10:47 AM?"</li>
 *   <li>Startup recovery: After a crash, the last run_state row shows the pre-crash state.</li>
 *   <li>Audit / compliance: Immutable record of all state transitions.</li>
 * </ul>
 *
 * <h2>Immutability</h2>
 * RunState is a record — once created, its fields cannot change.
 * The {@code run_state} table is append-only; no UPDATE ever touches its rows.
 *
 * <h2>Architecture note</h2>
 * Pure Java domain object — ZERO Spring/JPA annotations.
 */
public record RunState(
        UUID      id,
        UUID      runId,
        RunStatus fromStatus,       // NULL for the initial AWAITING_ENTRY entry
        RunStatus toStatus,
        String    triggerSource,    // e.g. "TICK_EVALUATION", "MANUAL_OVERRIDE"
        String    contextNote,      // human-readable reason for the transition
        Money     pnlAtTransition,  // snapshot of total P&L at this moment
        Instant   transitionedAt
) {
    public RunState {
        Objects.requireNonNull(id,              "id must not be null");
        Objects.requireNonNull(runId,           "runId must not be null");
        // fromStatus may be null (initial entry)
        Objects.requireNonNull(toStatus,        "toStatus must not be null");
        Objects.requireNonNull(triggerSource,   "triggerSource must not be null");
        Objects.requireNonNull(transitionedAt,  "transitionedAt must not be null");
    }

    // ── Factory methods ───────────────────────────────────────────────────

    /**
     * Create the very first RunState entry when a Run is created.
     * There is no "from" status — the run starts at AWAITING_ENTRY.
     */
    public static RunState initial(UUID runId, Instant at) {
        return initial(runId, RunStatus.AWAITING_ENTRY, "Run created and queued for entry", at);
    }

    public static RunState initialScheduled(UUID runId, Instant at) {
        return initial(runId, RunStatus.SCHEDULED, "Run created and scheduled for entry", at);
    }

    private static RunState initial(UUID runId, RunStatus status, String contextNote, Instant at) {
        return new RunState(
            UUID.randomUUID(),
            runId,
            null,
            status,
            "RUN_CREATED",
            contextNote,
            Money.ZERO,
            at
        );
    }

    /**
     * Create a RunState for a status transition.
     *
     * @param runId          the run this transition belongs to
     * @param from           the previous status
     * @param to             the new status
     * @param triggerSource  what caused the transition (e.g. "TICK_EVALUATION")
     * @param contextNote    optional human-readable context (may be null)
     * @param pnlSnapshot    P&L at the moment of transition (for audit)
     * @param at             when the transition occurred
     */
    public static RunState transition(
            UUID runId,
            RunStatus from,
            RunStatus to,
            String triggerSource,
            String contextNote,
            Money pnlSnapshot,
            Instant at) {
        return new RunState(
            UUID.randomUUID(),
            runId,
            from,
            to,
            triggerSource,
            contextNote,
            pnlSnapshot,
            at
        );
    }
}
