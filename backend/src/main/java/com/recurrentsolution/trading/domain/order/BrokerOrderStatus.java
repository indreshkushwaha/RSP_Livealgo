package com.recurrentsolution.trading.domain.order;

/**
 * Lifecycle states of a BrokerOrder — as seen by our application.
 *
 * <h2>Important distinction</h2>
 * This enum represents what OUR APPLICATION believes about an order's state.
 * Kite has its own status strings (OPEN, COMPLETE, CANCELLED, REJECTED, etc.).
 * Reconciliation maps Kite statuses to these application statuses.
 *
 * <h2>Database Contract</h2>
 * Every value here matches the {@code broker_order_status_check} CHECK constraint
 * in migration {@code V6__create_broker_order.sql}.
 *
 * <h2>State transitions</h2>
 * <pre>
 *   PENDING_PLACEMENT
 *       │                │
 *       │ (API call)     │ (API call fails)
 *       ▼                ▼
 *     OPEN          PLACEMENT_FAILED
 *       │
 *       ├──────── (full fill)  ──→  COMPLETE
 *       ├──────── (partial)    ──→  PARTIAL ──→ COMPLETE
 *       ├──────── (cancelled)  ──→  CANCELLED
 *       └──────── (rejected)   ──→  REJECTED
 * </pre>
 */
public enum BrokerOrderStatus {

    /**
     * Order has been created in our system but not yet sent to Kite.
     * This state exists so we can persist the order record before the API call —
     * if the application crashes after persisting but before calling Kite,
     * reconciliation can detect and handle the gap.
     */
    PENDING_PLACEMENT,

    /**
     * Order has been submitted to Kite and is live on the exchange.
     * Waiting for fill.
     */
    OPEN,

    /**
     * Order has been fully filled by the exchange.
     * {@code average_price} and {@code filled_quantity} are populated.
     * Terminal state.
     */
    COMPLETE,

    /**
     * Order was cancelled (either by us or by the exchange due to day end).
     * Terminal state.
     */
    CANCELLED,

    /**
     * Order was rejected by Kite or the exchange.
     * {@code status_message} contains the rejection reason.
     * Terminal state.
     */
    REJECTED,

    /**
     * Order has been partially filled.
     * {@code filled_quantity} > 0, {@code pending_quantity} > 0.
     * Will transition to COMPLETE when remaining quantity fills,
     * or to CANCELLED if the rest is cancelled.
     */
    PARTIAL,

    /**
     * The HTTP call to Kite's order placement API failed (network error, timeout, etc.).
     * {@code broker_order_id} is NULL — we don't know if Kite received the order.
     * This triggers immediate reconciliation to determine the true state.
     * Terminal state — reconciliation creates a new order if needed.
     */
    PLACEMENT_FAILED;

    /** Returns true if the order can still be modified or cancelled. */
    public boolean isModifiable() {
        return this == OPEN || this == PARTIAL;
    }

    /** Returns true if this is a terminal state — no further transitions. */
    public boolean isTerminal() {
        return this == COMPLETE || this == CANCELLED || this == REJECTED || this == PLACEMENT_FAILED;
    }

    /** Returns true if this order has resulted in any filled quantity. */
    public boolean hasFill() {
        return this == COMPLETE || this == PARTIAL;
    }

    /**
     * Returns true if this status requires immediate reconciliation
     * to determine if a position was actually opened or closed at the broker.
     */
    public boolean requiresReconciliation() {
        return this == PLACEMENT_FAILED || this == PARTIAL;
    }
}
