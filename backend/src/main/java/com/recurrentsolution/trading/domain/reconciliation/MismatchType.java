package com.recurrentsolution.trading.domain.reconciliation;

/**
 * Categories of divergence between application state and broker truth.
 */
public enum MismatchType {
    POSITION_MISSING,
    EXTRA_POSITION,
    QUANTITY_MISMATCH,
    DIRECTION_MISMATCH,
    ORDER_STATUS_MISMATCH,
    EXTRA_ORDER
}
