package com.recurrentsolution.trading.domain.reconciliation;

/**
 * Source that initiated a reconciliation cycle for a run.
 */
public enum ReconciliationTrigger {
    POST_EXECUTION,
    PERIODIC,
    STARTUP,
    /** User-initiated recovery from the UI while in RECOVERY_PENDING. */
    MANUAL_RECOVERY
}
