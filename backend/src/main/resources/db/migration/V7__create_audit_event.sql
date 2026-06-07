-- =============================================================
-- V7__create_audit_event.sql
-- =============================================================
-- Purpose: Immutable chronological log of every meaningful event
--          in the system's lifetime.
--
-- This is NOT a structured state table — it is an event log.
-- Think of it as a black box recorder.
--
-- Why a separate audit_event table?
--
--   run_state records: state machine transitions
--   audit_event records: everything else that happened
--
--   Examples of audit events:
--     - "Tick received: NIFTY at 22540.50"  (no, too high frequency)
--     - "Strategy evaluated: recommended EnterSpreadAction"
--     - "Broker order placed: orderId=240611100003400"
--     - "Reconciliation triggered: found 1 discrepancy"
--     - "Recovery attempt #1 started"
--     - "Manual square-off initiated by user admin@trading.local"
--     - "Max loss limit breached: PnL=-15000, limit=-14000"
--     - "WebSocket disconnected from Kite"
--
--   These events are invaluable for post-mortem analysis and are
--   the source of truth when the state machine cannot explain
--   "what exactly happened at 10:47 AM?"
--
-- Design decision — event_data as TEXT (JSON string):
--   Not JSONB. Reason:
--     JSONB parses and stores a binary representation, enabling
--     operators like @> and path queries. This is useful for
--     querying, but our audit events are write-heavy and
--     query-light (we rarely search event_data content in prod).
--     TEXT avoids the serialisation overhead on every insert.
--     If we need to search event_data later, we add a GIN index.
--
-- Append-only contract:
--   No UPDATE. No DELETE. Enforced by convention here.
--   PostgreSQL row-level security (RLS) to enforce this formally
--   is a future hardening step.
-- =============================================================

CREATE TABLE audit_event (
    id              UUID            PRIMARY KEY DEFAULT gen_random_uuid(),

    -- Which run this event belongs to.
    -- NULL allowed: some events are system-level, not run-specific
    -- (e.g. "WebSocket disconnected", "Startup recovery complete").
    run_id          UUID            REFERENCES run(id) ON DELETE SET NULL,

    -- Categorised event type for filtering
    -- Examples: ORDER_PLACED, RECONCILIATION_TRIGGERED, MAX_LOSS_BREACH,
    --           STRATEGY_EVALUATED, MANUAL_INTERVENTION, WEBSOCKET_EVENT,
    --           STARTUP_RECOVERY, BROKER_SESSION_CREATED
    event_type      VARCHAR(100)    NOT NULL,

    -- Severity level — mirrors standard log levels
    severity        VARCHAR(10)     NOT NULL DEFAULT 'INFO',

    -- Short human-readable summary (for dashboards, alerts)
    -- Max 500 chars — enough for a meaningful one-liner.
    message         VARCHAR(500)    NOT NULL,

    -- Full structured payload as JSON string.
    -- Contains all relevant context for this event.
    -- NULL if there is no additional context beyond the message.
    event_data      TEXT,

    -- Who or what generated this event
    -- Examples: "SYSTEM", "RunOrchestrator#42", "ReconciliationJob",
    --           "user:admin@trading.local"
    source          VARCHAR(200)    NOT NULL DEFAULT 'SYSTEM',

    -- When the event occurred (monotonically increasing within a run)
    occurred_at     TIMESTAMPTZ     NOT NULL DEFAULT NOW(),

    -- Constraints
    CONSTRAINT audit_severity_check CHECK (
        severity IN ('DEBUG', 'INFO', 'WARN', 'ERROR', 'CRITICAL')
    )
);

COMMENT ON TABLE  audit_event IS 'Immutable chronological event log. Append-only — never UPDATE or DELETE rows.';
COMMENT ON COLUMN audit_event.run_id IS 'NULL for system-level events not tied to a specific run.';
COMMENT ON COLUMN audit_event.event_type IS 'Categorical event type. Use SCREAMING_SNAKE_CASE.';
COMMENT ON COLUMN audit_event.event_data IS 'JSON string with full event context. Use TEXT not JSONB for write performance.';
COMMENT ON COLUMN audit_event.source IS 'Which component emitted this event.';
