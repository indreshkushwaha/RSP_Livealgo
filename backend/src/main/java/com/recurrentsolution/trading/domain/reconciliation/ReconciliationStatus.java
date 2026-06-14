package com.recurrentsolution.trading.domain.reconciliation;

/**
 * Outcome of comparing a run aggregate against broker state.
 */
public enum ReconciliationStatus {
    MATCHED,
    MISMATCH,
    UNKNOWN
}
