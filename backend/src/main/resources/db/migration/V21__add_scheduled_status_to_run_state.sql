-- V21: Allow SCHEDULED and ENTRY_IN_PROGRESS in run_state history

ALTER TABLE run_state DROP CONSTRAINT run_state_to_status_check;
ALTER TABLE run_state ADD CONSTRAINT run_state_to_status_check CHECK (
    to_status IN (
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
