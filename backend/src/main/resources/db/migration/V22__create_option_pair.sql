CREATE TABLE option_pair (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    run_id       UUID NOT NULL REFERENCES run(id) ON DELETE CASCADE,
    pair_type    VARCHAR(10) NOT NULL,
    status       VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    phase        INT NOT NULL DEFAULT 0,
    short_leg_id UUID NOT NULL,
    long_leg_id  UUID NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT option_pair_type_check CHECK (pair_type IN ('CE', 'PE')),
    CONSTRAINT option_pair_status_check CHECK (status IN ('PENDING','ACTIVE','CLOSED','FINAL_CLOSED')),
    CONSTRAINT uq_option_pair_run_type UNIQUE (run_id, pair_type)
);
