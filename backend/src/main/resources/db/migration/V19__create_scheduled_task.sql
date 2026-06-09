-- V19: Create scheduled_task table for managing entry/exit triggers
CREATE TABLE scheduled_task (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    run_id        UUID NOT NULL REFERENCES run(id) ON DELETE CASCADE,
    task_type     VARCHAR(20) NOT NULL,  -- 'ENTRY', 'EXIT'
    trigger_time  TIMESTAMPTZ NOT NULL,
    timezone      VARCHAR(50) NOT NULL DEFAULT 'Asia/Kolkata',
    status        VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    fired_at      TIMESTAMPTZ,
    CONSTRAINT scheduled_task_type_check CHECK (task_type IN ('ENTRY', 'EXIT')),
    CONSTRAINT scheduled_task_status_check CHECK (status IN ('PENDING', 'FIRED', 'CANCELLED'))
);

CREATE INDEX idx_scheduled_task_run_id ON scheduled_task(run_id);
CREATE INDEX idx_scheduled_task_status_trigger ON scheduled_task(status, trigger_time);

COMMENT ON TABLE scheduled_task IS 'Holds delayed entry/exit triggers for trading runs.';
