-- V13: Per-user per-strategy run configuration (default values).
--
-- Why: Each user may want different default stoploss, lot size, etc.
--      when creating a run. Storing one config per user per strategy
--      means the UI can pre-populate the "New Run" form with the user's
--      last-saved preferences instead of system hardcoded values.
--
-- Uniqueness: (user_id, strategy_name) — exactly one config per user per strategy.
--
-- Design: configurable fields are stored as columns (not JSON) so they are
--         queryable and the DB enforces data-type constraints. Strategy-specific
--         extra config can be added as nullable columns in future migrations.

CREATE TABLE run_config (
    id               UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id          VARCHAR(100)  NOT NULL,
    strategy_name    VARCHAR(100)  NOT NULL,

    -- User-configurable fields (overrides system hardcoded defaults)
    target_instrument VARCHAR(50)  NOT NULL,
    max_loss_limit    NUMERIC(15,2) NOT NULL,
    lot_size          INT           NOT NULL,
    quantity_per_lot  INT           NOT NULL,

    -- Audit
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ   NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_run_config_user_strategy UNIQUE (user_id, strategy_name),

    CONSTRAINT run_config_lot_size_positive      CHECK (lot_size > 0),
    CONSTRAINT run_config_qty_per_lot_positive   CHECK (quantity_per_lot > 0),
    CONSTRAINT run_config_max_loss_positive      CHECK (max_loss_limit > 0)
);

CREATE INDEX idx_run_config_user_id       ON run_config (user_id);
CREATE INDEX idx_run_config_strategy_name ON run_config (strategy_name);

COMMENT ON TABLE run_config IS
    'Per-user per-strategy default configuration. '
    'One row per (user_id, strategy_name) pair. '
    'Used to pre-populate the New Run form and as the reference config snapshot on each run.';
