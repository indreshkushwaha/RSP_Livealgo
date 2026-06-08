-- =============================================================
-- V9__add_instrument_token_to_broker_order.sql
-- =============================================================
-- Adds instrument_token column to broker_order table.
-- This column was added to BrokerOrderJpaEntity for query
-- efficiency (avoids joining to instrument lookup table).
-- =============================================================

ALTER TABLE broker_order
    ADD COLUMN IF NOT EXISTS instrument_token BIGINT NOT NULL DEFAULT 0;

COMMENT ON COLUMN broker_order.instrument_token IS 'Denormalised instrument token from the broker for efficient lookups. Matches Kite instrument_token field.';
