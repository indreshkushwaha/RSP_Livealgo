-- =============================================================
-- V2__create_broker_session.sql
-- =============================================================
-- Purpose: Store Zerodha Kite login sessions.
--
-- Why this table exists:
--   Kite requires a 2-step OAuth login. The resulting access_token
--   expires daily. We persist the active session so that:
--     1. Application restarts can reuse an active token
--        (avoids re-login during intraday restarts)
--     2. Reconciliation can verify the token is still valid
--        before attempting any broker API call
--     3. Multiple backend instances (future) share one session
--
-- Why this table comes before 'run':
--   The 'run' table will optionally reference broker_session to
--   record which session was active when the run was started.
--   FK ordering requires this table to exist first.
--
-- Design decisions:
--   - Only ONE row should ever be ACTIVE at a time.
--     Enforced by a partial unique index on (is_active = true).
--   - access_token is stored as VARCHAR — it is a Kite-generated
--     opaque string, not a UUID. We never interpret its contents.
--   - token_expiry is TIMESTAMPTZ — Kite tokens expire at 6 AM IST
--     (00:30 UTC) the next day. We store UTC, compare in UTC.
-- =============================================================

CREATE TABLE broker_session (
    id              UUID            PRIMARY KEY DEFAULT gen_random_uuid(),

    -- The broker this session belongs to.
    -- VARCHAR not ENUM: easier to add brokers without ALTER TYPE lock.
    broker_name     VARCHAR(50)     NOT NULL DEFAULT 'ZERODHA',

    -- Kite OAuth credentials
    api_key         VARCHAR(100)    NOT NULL,
    access_token    VARCHAR(500)    NOT NULL,
    public_token    VARCHAR(500),

    -- Kite user identity (useful for audit trail)
    broker_user_id  VARCHAR(100),
    broker_username VARCHAR(200),

    -- Lifecycle
    is_active       BOOLEAN         NOT NULL DEFAULT FALSE,
    token_expiry    TIMESTAMPTZ     NOT NULL,

    -- Audit
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ     NOT NULL DEFAULT NOW(),

    -- Constraints
    CONSTRAINT broker_session_broker_name_check
        CHECK (broker_name IN ('ZERODHA'))
);

COMMENT ON TABLE  broker_session IS 'Stores broker OAuth sessions. Only one row is ACTIVE at any time.';
COMMENT ON COLUMN broker_session.access_token IS 'Kite access token. Opaque string, expires at 06:00 IST next day.';
COMMENT ON COLUMN broker_session.is_active IS 'TRUE for the current live session. Enforced as unique via partial index.';

-- Partial unique index: only one row may have is_active = TRUE.
-- A partial index is cheaper than a full unique constraint because
-- it only indexes the active row, not the entire history.
CREATE UNIQUE INDEX uidx_broker_session_single_active
    ON broker_session (broker_name)
    WHERE is_active = TRUE;
