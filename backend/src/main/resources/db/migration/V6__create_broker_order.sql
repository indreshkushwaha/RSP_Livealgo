-- =============================================================
-- V6__create_broker_order.sql
-- =============================================================
-- Purpose: Records every order placed with the broker.
--
-- Why a separate table from leg?
--
--   One leg can produce multiple broker orders:
--     1. Initial entry order (market order)
--     2. If partial fill → a second order for the remainder
--     3. Square-off order
--     4. Recovery orders (if sq-off failed and was retried)
--
--   The leg tracks the net position (entry_price = avg fill).
--   The broker_order table tracks the raw history of everything
--   sent to Zerodha — including retries, partial fills, rejections.
--
--   This is critical for reconciliation:
--     "The leg says it's ACTIVE but did the entry order actually fill?
--      Let me check broker_order for this leg."
--
-- Key design decisions:
--
--   broker_order_id (VARCHAR, not BIGINT):
--     Kite order IDs look like "240611100003400" — they are strings.
--     Storing as BIGINT would technically work but is fragile:
--     if Kite ever changes format, we'd need an ALTER COLUMN.
--     VARCHAR is the safe, explicit choice.
--
--   order_type:
--     MARKET = execute immediately at best price
--     LIMIT   = execute at a specific price or better
--     SL      = stop-loss trigger order
--     SL_M    = stop-loss market (trigger → market)
--
--   order_status vs leg.status:
--     broker_order.order_status reflects what KITE says.
--     leg.status reflects what the APPLICATION believes.
--     Reconciliation aligns these two whenever they diverge.
--
--   average_price:
--     For a MARKET order this is the actual fill price.
--     For a LIMIT order this may differ from the limit price.
--     NULL until the order reaches COMPLETE status.
--
--   is_entry vs is_exit:
--     Quickly identifies whether this order opened or closed a position.
-- =============================================================

CREATE TABLE broker_order (
    id                  UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    run_id              UUID            NOT NULL REFERENCES run(id) ON DELETE CASCADE,
    leg_id              UUID            NOT NULL REFERENCES leg(id) ON DELETE CASCADE,

    -- Kite-assigned order identifier
    -- NULL until the order is successfully placed (placement can fail)
    broker_order_id     VARCHAR(50),

    -- What kind of order this is
    order_type          VARCHAR(10)     NOT NULL DEFAULT 'MARKET',
    product_type        VARCHAR(10)     NOT NULL DEFAULT 'MIS',   -- MIS = intraday, NRML = overnight

    -- Transaction details
    trading_symbol      VARCHAR(50)     NOT NULL,
    exchange            VARCHAR(20)     NOT NULL DEFAULT 'NFO',
    transaction_type    VARCHAR(4)      NOT NULL,   -- BUY or SELL
    quantity            INTEGER         NOT NULL,

    -- Pricing
    price               NUMERIC(15,2),   -- for LIMIT orders; NULL for MARKET
    trigger_price       NUMERIC(15,2),   -- for SL orders
    average_price       NUMERIC(15,2),   -- actual fill price (populated on COMPLETE)

    -- Fill tracking
    filled_quantity     INTEGER         NOT NULL DEFAULT 0,
    pending_quantity    INTEGER         NOT NULL DEFAULT 0,
    cancelled_quantity  INTEGER         NOT NULL DEFAULT 0,

    -- Order lifecycle status (mirrors Kite order status values)
    order_status        VARCHAR(30)     NOT NULL DEFAULT 'PENDING_PLACEMENT',

    -- Position classification
    is_entry_order      BOOLEAN         NOT NULL DEFAULT FALSE,
    is_exit_order       BOOLEAN         NOT NULL DEFAULT FALSE,

    -- Error details (populated when Kite rejects the order)
    status_message      TEXT,           -- Kite error message if rejected

    -- Timestamps
    placed_at           TIMESTAMPTZ,    -- when we called Kite API
    broker_timestamp    TIMESTAMPTZ,    -- timestamp from Kite's order response
    filled_at           TIMESTAMPTZ,    -- when order reached COMPLETE status

    -- Audit
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT NOW(),

    -- Constraints
    CONSTRAINT broker_order_type_check CHECK (
        order_type IN ('MARKET', 'LIMIT', 'SL', 'SL_M')
    ),
    CONSTRAINT broker_order_txn_check CHECK (
        transaction_type IN ('BUY', 'SELL')
    ),
    CONSTRAINT broker_order_product_check CHECK (
        product_type IN ('MIS', 'NRML', 'CNC')
    ),
    CONSTRAINT broker_order_status_check CHECK (
        order_status IN (
            'PENDING_PLACEMENT',    -- not yet sent to Kite
            'OPEN',                 -- sent to Kite, awaiting fill
            'COMPLETE',             -- fully filled
            'CANCELLED',            -- cancelled before fill
            'REJECTED',             -- rejected by exchange or Kite
            'PARTIAL',              -- partially filled, rest pending
            'PLACEMENT_FAILED'      -- Kite API call itself failed
        )
    ),
    CONSTRAINT broker_order_entry_exit_check CHECK (
        NOT (is_entry_order AND is_exit_order)
    ),
    CONSTRAINT broker_order_qty_positive CHECK (quantity > 0)
);

COMMENT ON TABLE  broker_order IS 'Every order sent to the broker. One leg may have multiple orders (retries, partial fills).';
COMMENT ON COLUMN broker_order.broker_order_id IS 'Kite-assigned order ID. NULL until placement succeeds. VARCHAR because Kite IDs are strings.';
COMMENT ON COLUMN broker_order.order_status IS 'Broker-side status. Reconciliation aligns this with leg.status.';
COMMENT ON COLUMN broker_order.average_price IS 'Actual fill price from exchange. NULL until COMPLETE.';
COMMENT ON COLUMN broker_order.is_entry_order IS 'TRUE if this order opened the leg position.';
COMMENT ON COLUMN broker_order.is_exit_order IS 'TRUE if this order closed the leg position.';
