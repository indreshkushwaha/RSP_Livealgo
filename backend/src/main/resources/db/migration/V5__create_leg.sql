-- =============================================================
-- V5__create_leg.sql
-- =============================================================
-- Purpose: A Leg is one side of a trade within a Run.
--
-- For Nifty ATM Short Straddle:
--   Run has exactly 2 legs:
--     Leg 1: SELL CE (call option at ATM strike)
--     Leg 2: SELL PE (put option at ATM strike)
--
--   Future strategies (strangles, spreads) will have more legs.
--   The schema supports N legs per run.
--
-- Leg lifecycle:
--   PENDING → ENTRY_ORDERED → ACTIVE → EXIT_ORDERED → CLOSED
--                                         ↑
--                                    (square-off)
--
-- Design decisions:
--
--   instrument_token (BIGINT):
--     Zerodha identifies instruments by a numeric token
--     (e.g. 12345678 for NIFTY2461819000CE).
--     This token is used to subscribe to tick data.
--     It's a BIGINT because Kite instrument tokens can exceed
--     the INT range (they are 32-bit unsigned, up to 4,294,967,295).
--
--   trading_symbol (VARCHAR):
--     Human-readable symbol: "NIFTY24JUN19000CE"
--     Used for display and order placement.
--
--   option_type: CE or PE — determines which Leg this is.
--
--   strike_price as NUMERIC(10,2):
--     Nifty strikes are in multiples of 50 (e.g. 22500.00).
--     NUMERIC ensures no floating-point rounding.
--
--   entry_price / exit_price as NUMERIC(15,2):
--     Actual fill price from broker. NULL until filled.
--
--   quantity: Total quantity = lot_size × quantity_per_lot.
--     Stored directly for fast P&L calculation.
--     Negative = short position (we sell in a short straddle).
--
--   leg_pnl: Computed by application after leg close.
--     = (entry_price - exit_price) × quantity   [for short]
-- =============================================================

CREATE TABLE leg (
    id                  UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    run_id              UUID            NOT NULL REFERENCES run(id) ON DELETE CASCADE,

    -- Position in the strategy (1 = first leg, 2 = second, etc.)
    leg_number          INTEGER         NOT NULL,

    -- Instrument identification
    instrument_token    BIGINT          NOT NULL,   -- Kite numeric token for tick subscription
    trading_symbol      VARCHAR(50)     NOT NULL,   -- e.g. NIFTY24JUN19000CE
    exchange            VARCHAR(20)     NOT NULL DEFAULT 'NFO',

    -- Option details
    option_type         VARCHAR(2)      NOT NULL,   -- CE or PE
    strike_price        NUMERIC(10,2)   NOT NULL,
    expiry_date         DATE            NOT NULL,

    -- Position side — always SELL for short straddle
    -- BUY kept for future strategies (protective spreads, etc.)
    side                VARCHAR(4)      NOT NULL DEFAULT 'SELL',

    -- Quantity
    quantity            INTEGER         NOT NULL,   -- total qty (lots × qty_per_lot), negative = short

    -- Status — mirrors leg lifecycle state machine
    status              VARCHAR(20)     NOT NULL DEFAULT 'PENDING',

    -- Entry fill details (populated after ENTRY_ORDERED → ACTIVE)
    -- NOTE: No FK constraint here — broker_order.leg_id is the canonical FK direction.
    -- entry_order_id is a denormalised convenience reference populated by the application.
    entry_order_id      UUID,           -- references broker_order(id), app-managed
    entry_price         NUMERIC(15,2),  -- actual average fill price from broker
    entry_at            TIMESTAMPTZ,

    -- Exit fill details (populated after EXIT_ORDERED → CLOSED)
    exit_order_id       UUID,           -- references broker_order(id), app-managed
    exit_price          NUMERIC(15,2),
    exit_at             TIMESTAMPTZ,

    -- P&L for this specific leg (computed on close)
    leg_pnl             NUMERIC(15,2),

    -- Audit
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT NOW(),

    -- Constraints
    CONSTRAINT leg_option_type_check CHECK (option_type IN ('CE', 'PE')),
    CONSTRAINT leg_side_check        CHECK (side IN ('BUY', 'SELL')),
    CONSTRAINT leg_status_check      CHECK (
        status IN ('PENDING', 'ENTRY_ORDERED', 'ACTIVE', 'EXIT_ORDERED', 'CLOSED', 'FAILED')
    ),
    CONSTRAINT leg_number_positive   CHECK (leg_number > 0),
    CONSTRAINT leg_unique_per_run    UNIQUE (run_id, leg_number)
);

COMMENT ON TABLE  leg IS 'One side of a trade within a Run. Short straddle has 2 legs (CE + PE).';
COMMENT ON COLUMN leg.instrument_token IS 'Zerodha Kite instrument token. Used to subscribe to tick data via WebSocket.';
COMMENT ON COLUMN leg.quantity IS 'Negative for short positions (SELL). Positive for long.';
COMMENT ON COLUMN leg.leg_pnl IS 'Realised P&L for this leg. NULL until leg is CLOSED.';
