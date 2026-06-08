-- Per-user strategy configuration overrides.
CREATE TABLE user_strategy_config (
    user_id         UUID            NOT NULL,
    strategy_type   VARCHAR(50)     NOT NULL,
    config_json     JSONB           NOT NULL,
    updated_at      TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, strategy_type)
);

CREATE INDEX idx_user_strategy_config_user_id
    ON user_strategy_config (user_id);
