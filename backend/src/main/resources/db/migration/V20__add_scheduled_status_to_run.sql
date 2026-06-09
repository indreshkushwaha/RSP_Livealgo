-- V20: Add scheduled statuses and configuration snapshot columns to run table

ALTER TABLE run ADD COLUMN config_snapshot_id UUID;
ALTER TABLE run ADD COLUMN config_snapshot JSONB;

ALTER TABLE run DROP CONSTRAINT run_status_check;
ALTER TABLE run ADD CONSTRAINT run_status_check CHECK (
    status IN (
        'SCHEDULED',
        'ENTRY_IN_PROGRESS',
        'AWAITING_ENTRY',
        'ACTIVE',
        'SQUARING_OFF',
        'COMPLETED',
        'RECOVERY_PENDING',
        'DEGRADED',
        'MANUAL_INTERVENTION_REQUIRED'
    )
);

COMMENT ON COLUMN run.config_snapshot_id IS 'UUID identifying the configuration snapshot frozen at run creation.';
COMMENT ON COLUMN run.config_snapshot IS 'PhaseSpreadConfig frozen as JSONB at run creation.';
