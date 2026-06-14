package com.recurrentsolution.trading.domain.reconciliation;

/**
 * Recovery actions planned by {@code RecoveryPlanner} and executed by {@code RunOrchestrator}.
 * Distinct from {@code domain.strategy.RecoveryAction} (strategy order-failure pause).
 */
public enum RecoveryStepType {
    IMPORT_POSITION,
    IMPORT_ORDER,
    SYNC_QUANTITY,
    SYNC_STATUS,
    MARK_COMPLETED,
    CLOSE_ORPHAN_POSITION,
    REBUILD_MEMORY,
    MANUAL_INTERVENTION
}
