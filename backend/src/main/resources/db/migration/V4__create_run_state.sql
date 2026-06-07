-- =============================================================
-- V4__create_run_state.sql
-- =============================================================
-- Purpose: Full history of every status transition for a Run.
--
-- Why a separate table instead of just run.status?
--
--   run.status is the CURRENT state — the latest snapshot.
--   run_state is the HISTORY — every transition ever made.
--
--   This matters for:
--     1. Debugging: "Why did this run go to DEGRADED at 10:32 AM?"
--     2. Reconciliation: "Was this run ever SQUARING_OFF before
--        we lost connectivity?" → We can replay the state machine.
--     3. Audit / compliance: Full immutable record.
--     4. Recovery: After restart, we look at the last run_state
--        record to determine the pre-crash state.
--
--   The run_state table is APPEND-ONLY — rows are never updated
--   or deleted. This is enforced by convention here and by the
--   RunOrchestrator's single-writer design in the Java layer.
--
-- Relationship:
--   run (1) → run_state (many)
--   The latest row with the highest transitioned_at
--   equals run.status.
--
-- Design decision — no updated_at column:
--   Append-only tables must not have updated_at. If someone
--   accidentally issues an UPDATE against this table, the missing
--   column makes it obvious. Triggers to prevent UPDATE will be
--   added in a future hardening migration if needed.
-- =============================================================

CREATE TABLE run_state (
    id                  UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    run_id              UUID            NOT NULL REFERENCES run(id) ON DELETE CASCADE,

    -- The state transition recorded in this row
    from_status         VARCHAR(50),    -- NULL for the initial AWAITING_ENTRY entry
    to_status           VARCHAR(50)     NOT NULL,

    -- When the transition was recorded by the application
    transitioned_at     TIMESTAMPTZ     NOT NULL DEFAULT NOW(),

    -- What triggered this transition
    -- Examples: "TICK_EVALUATION", "MANUAL_OVERRIDE", "RECONCILIATION", "STARTUP_RECOVERY"
    trigger_source      VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',

    -- Optional human-readable context for the transition
    -- Example: "P&L crossed max loss threshold: -15000"
    context_note        TEXT,

    -- Snapshot of P&L at the moment of this transition
    -- (so we can reconstruct what the numbers looked like at each state)
    pnl_at_transition   NUMERIC(15,2),

    -- Constraints
    CONSTRAINT run_state_to_status_check CHECK (
        to_status IN (
            'AWAITING_ENTRY',
            'ACTIVE',
            'SQUARING_OFF',
            'COMPLETED',
            'RECOVERY_PENDING',
            'DEGRADED',
            'MANUAL_INTERVENTION_REQUIRED'
        )
    )
);

COMMENT ON TABLE  run_state IS 'Immutable state transition log for Run. Append-only — never UPDATE or DELETE.';
COMMENT ON COLUMN run_state.from_status IS 'NULL only for the initial AWAITING_ENTRY transition.';
COMMENT ON COLUMN run_state.trigger_source IS 'What caused this transition: TICK_EVALUATION, MANUAL_OVERRIDE, RECONCILIATION, STARTUP_RECOVERY.';
COMMENT ON COLUMN run_state.pnl_at_transition IS 'Snapshot of realised+unrealised PnL at the moment of this transition.';
