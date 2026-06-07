-- =============================================================
-- V3__create_run.sql
-- =============================================================
-- Purpose: The Run table — aggregate root of the entire domain.
--
-- A "Run" is one execution of a trading strategy.
-- Example: "Execute Nifty ATM Short Straddle on 2024-06-07"
--
-- One Run contains:
--   - The strategy configuration (which strikes to sell)
--   - The current status (AWAITING_ENTRY → ACTIVE → COMPLETED)
--   - The realised and unrealised P&L
--   - References to its legs (see leg table)
--
-- Design decisions:
--
--   status as VARCHAR + CHECK:
--     The exact set of statuses is defined in RunStatus enum:
--       AWAITING_ENTRY, ACTIVE, SQUARING_OFF, COMPLETED,
--       RECOVERY_PENDING, DEGRADED, MANUAL_INTERVENTION_REQUIRED
--     We use VARCHAR + CHECK instead of a PG ENUM type.
--     Reason: Adding a new status to a PG ENUM requires ALTER TYPE
--     which takes ACCESS EXCLUSIVE lock. With VARCHAR + CHECK we
--     can add new values in a new migration without locking the table.
--
--   strategy_name as VARCHAR:
--     Future strategies (strangles, spreads, etc.) will be added.
--     Keeping this as a string keeps the table extensible.
--
--   target_instrument: The underlying (e.g. "NIFTY").
--   expiry_date: Which weekly/monthly expiry this run trades.
--
--   Monetary columns as NUMERIC(15,2):
--     Never FLOAT. FLOAT is binary approximation. 0.1 + 0.2 ≠ 0.3.
--     NUMERIC is exact decimal. 15 total digits, 2 decimal places.
--     Maximum representable: 9,999,999,999,999.99 (10 trillion) — safe.
--
--   max_loss_limit: The stop-loss for the entire run.
--     When realised_pnl + unrealised_pnl < -max_loss_limit,
--     the RunOrchestrator triggers SQUARING_OFF.
-- =============================================================

CREATE TABLE run (
    id                  UUID            PRIMARY KEY DEFAULT gen_random_uuid(),

    -- Strategy identity
    strategy_name       VARCHAR(100)    NOT NULL,
    target_instrument   VARCHAR(50)     NOT NULL,   -- e.g. NIFTY, BANKNIFTY
    expiry_date         DATE            NOT NULL,   -- e.g. 2024-06-13

    -- Status — matches RunStatus enum exactly
    status              VARCHAR(50)     NOT NULL DEFAULT 'AWAITING_ENTRY',

    -- Risk parameters (set at run creation, immutable after ACTIVE)
    max_loss_limit      NUMERIC(15,2)   NOT NULL,   -- absolute INR amount
    lot_size            INTEGER         NOT NULL,   -- number of lots
    quantity_per_lot    INTEGER         NOT NULL,   -- exchange lot size (e.g. 50 for Nifty)

    -- P&L tracking
    realised_pnl        NUMERIC(15,2)   NOT NULL DEFAULT 0.00,
    unrealised_pnl      NUMERIC(15,2)   NOT NULL DEFAULT 0.00,
    total_charges       NUMERIC(15,2)   NOT NULL DEFAULT 0.00,   -- brokerage + STT + etc.

    -- Entry / exit tracking
    entry_at            TIMESTAMPTZ,    -- when first leg was entered
    exit_at             TIMESTAMPTZ,    -- when last leg was squared off
    entry_spot_price    NUMERIC(15,2),  -- Nifty spot at time of entry
    exit_spot_price     NUMERIC(15,2),  -- Nifty spot at time of exit

    -- Session linkage (which broker session was active for this run)
    broker_session_id   UUID            REFERENCES broker_session(id) ON DELETE SET NULL,

    -- Failure / recovery context (populated when status becomes DEGRADED)
    failure_reason      TEXT,
    recovery_attempts   INTEGER         NOT NULL DEFAULT 0,

    -- Optimistic locking — prevents concurrent writes from different JVM instances
    -- (relevant when we add multi-node support)
    version             BIGINT          NOT NULL DEFAULT 0,

    -- Audit
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'system',

    -- Constraints
    CONSTRAINT run_status_check CHECK (
        status IN (
            'AWAITING_ENTRY',
            'ACTIVE',
            'SQUARING_OFF',
            'COMPLETED',
            'RECOVERY_PENDING',
            'DEGRADED',
            'MANUAL_INTERVENTION_REQUIRED'
        )
    ),
    CONSTRAINT run_max_loss_positive CHECK (max_loss_limit > 0),
    CONSTRAINT run_lot_size_positive  CHECK (lot_size > 0),
    CONSTRAINT run_qty_per_lot_positive CHECK (quantity_per_lot > 0),
    CONSTRAINT run_exit_after_entry CHECK (
        exit_at IS NULL OR entry_at IS NULL OR exit_at >= entry_at
    )
);

COMMENT ON TABLE  run IS 'Aggregate root. One row = one execution of a trading strategy.';
COMMENT ON COLUMN run.status IS 'Current run lifecycle state. Matches RunStatus enum.';
COMMENT ON COLUMN run.realised_pnl IS 'Confirmed P&L from closed legs (execution confirmed by broker).';
COMMENT ON COLUMN run.unrealised_pnl IS 'Mark-to-market P&L from open legs. Updated from QuoteCache.';
COMMENT ON COLUMN run.version IS 'Optimistic locking version. Incremented on every JPA merge.';
COMMENT ON COLUMN run.failure_reason IS 'Human-readable description of what went wrong. NULL when healthy.';
