-- Platform-level default configuration per strategy type.
CREATE TABLE strategy_definition (
    strategy_type   VARCHAR(50)     PRIMARY KEY,
    version         BIGINT          NOT NULL,
    config_json     JSONB           NOT NULL,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ     NOT NULL DEFAULT NOW()
);
