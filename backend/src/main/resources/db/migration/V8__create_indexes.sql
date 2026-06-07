-- =============================================================
-- V8__create_indexes.sql
-- =============================================================
-- Purpose: All performance indexes for the trading platform.
--
-- Why a separate migration for indexes?
--
--   Indexes are separate from table structure concerns:
--     - Tables define what data is stored (structure)
--     - Indexes define how that data is efficiently accessed (performance)
--
--   Keeping indexes in one file means:
--     1. Easy to review all access patterns in one place
--     2. Easier to add/drop individual indexes without touching
--        the table creation migration
--     3. If indexes need to be rebuilt (REINDEX), we can reference
--        this file to understand intent
--
-- Index naming convention:
--   idx_{table}_{columns}
--   uidx_{table}_{columns}   (unique)
--   Note: uidx_broker_session_single_active is already in V2.
--
-- Access patterns driving each index:
--   See comments below each CREATE INDEX.
-- =============================================================

-- =============================================================
-- run
-- =============================================================

-- Primary access pattern: load all ACTIVE runs at startup.
-- RunRegistry.rebuildFromDatabase() queries:
--   SELECT * FROM run WHERE status NOT IN ('COMPLETED')
-- A partial index on non-completed runs is smaller and faster
-- than a full index on status.
CREATE INDEX idx_run_active_statuses
    ON run (status)
    WHERE status NOT IN ('COMPLETED');

-- Dashboard query: "show me today's runs"
CREATE INDEX idx_run_expiry_date
    ON run (expiry_date DESC);

-- Reconciliation: "find runs for instrument NIFTY"
CREATE INDEX idx_run_instrument
    ON run (target_instrument, expiry_date DESC);

-- Startup recovery: find runs by session
CREATE INDEX idx_run_broker_session
    ON run (broker_session_id)
    WHERE broker_session_id IS NOT NULL;

-- =============================================================
-- run_state
-- =============================================================

-- Most common query: "give me the full state history for this run"
-- Used in: UI run detail page, reconciliation, post-mortem analysis
CREATE INDEX idx_run_state_run_id_time
    ON run_state (run_id, transitioned_at DESC);

-- "What was the last state transition?" — used by startup recovery
-- to determine what state a run was in before crash.
-- The DESC ordering means the planner can return the first row
-- without scanning the whole index.
CREATE INDEX idx_run_state_latest
    ON run_state (run_id, transitioned_at DESC)
    WHERE to_status NOT IN ('COMPLETED');

-- =============================================================
-- leg
-- =============================================================

-- Most common query: "load all legs for this run"
-- Used by: RunOrchestrator restoration, dashboard, reconciliation
CREATE INDEX idx_leg_run_id
    ON leg (run_id, leg_number ASC);

-- Tick subscription lookup:
-- TokenSubscriptionRegistry.getRunsForToken() needs:
--   SELECT DISTINCT run_id FROM leg WHERE instrument_token = ? AND status = 'ACTIVE'
-- This index serves that query exactly.
CREATE INDEX idx_leg_instrument_token_active
    ON leg (instrument_token)
    WHERE status IN ('ACTIVE', 'ENTRY_ORDERED', 'EXIT_ORDERED');

-- Reconciliation: find all open legs (need broker status check)
CREATE INDEX idx_leg_open_status
    ON leg (status, run_id)
    WHERE status NOT IN ('CLOSED', 'FAILED');

-- =============================================================
-- broker_order
-- =============================================================

-- Load all orders for a leg (entry + exit history)
CREATE INDEX idx_broker_order_leg_id
    ON broker_order (leg_id, created_at DESC);

-- Load all orders for a run (used in run detail page)
CREATE INDEX idx_broker_order_run_id
    ON broker_order (run_id, created_at DESC);

-- Reconciliation: find orders in non-terminal states.
-- "Which orders are we still waiting on?"
CREATE INDEX idx_broker_order_open
    ON broker_order (order_status, run_id)
    WHERE order_status IN ('PENDING_PLACEMENT', 'OPEN', 'PARTIAL');

-- Find order by Kite broker_order_id (used in order status callbacks)
-- Partial: only index rows where broker_order_id is not null
CREATE UNIQUE INDEX uidx_broker_order_kite_id
    ON broker_order (broker_order_id)
    WHERE broker_order_id IS NOT NULL;

-- =============================================================
-- audit_event
-- =============================================================

-- Primary access: "show me all events for this run, newest first"
CREATE INDEX idx_audit_event_run_id_time
    ON audit_event (run_id, occurred_at DESC)
    WHERE run_id IS NOT NULL;

-- Alert filtering: "show me all ERROR/CRITICAL events today"
CREATE INDEX idx_audit_event_severity_time
    ON audit_event (severity, occurred_at DESC)
    WHERE severity IN ('ERROR', 'CRITICAL');

-- System-level event lookup (no run_id)
CREATE INDEX idx_audit_event_type_time
    ON audit_event (event_type, occurred_at DESC);

-- =============================================================
-- broker_session
-- =============================================================

-- "Get the current active session" — most frequent broker_session query
-- uidx_broker_session_single_active already in V2 handles uniqueness.
-- This covers the common lookup pattern:
CREATE INDEX idx_broker_session_active
    ON broker_session (is_active, broker_name)
    WHERE is_active = TRUE;
