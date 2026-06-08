-- =============================================================
-- V10: Per-user broker credentials + user_id on broker_session
-- =============================================================
-- Stores each user's Zerodha API key/secret in the database (plain text for now;
-- encryption will be added in a future phase).

CREATE TABLE broker_credential (
    id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     VARCHAR(100) NOT NULL,
    broker_type VARCHAR(50)  NOT NULL DEFAULT 'ZERODHA',
    api_key     VARCHAR(100) NOT NULL,
    api_secret  VARCHAR(200) NOT NULL,
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT broker_credential_broker_type_check
        CHECK (broker_type IN ('ZERODHA'))
);

-- At most one active credential per user per broker type
CREATE UNIQUE INDEX uidx_broker_credential_active_user
    ON broker_credential (user_id, broker_type)
    WHERE active = TRUE;

CREATE INDEX idx_broker_credential_user_id ON broker_credential (user_id);

-- Add platform user_id to broker_session for multi-tenant session isolation
ALTER TABLE broker_session ADD COLUMN user_id VARCHAR(100) NOT NULL DEFAULT 'system';

CREATE INDEX idx_broker_session_user_id ON broker_session (user_id);

-- Replace global single-active constraint with per-user constraint
DROP INDEX IF EXISTS uidx_broker_session_single_active;

CREATE UNIQUE INDEX uidx_broker_session_active_user
    ON broker_session (user_id, broker_name)
    WHERE is_active = TRUE;
