package com.recurrentsolution.trading.domain.common;

/**
 * Transaction side — BUY or SELL.
 *
 * <h2>Database Contract</h2>
 * Values match:
 * <ul>
 *   <li>{@code leg_side_check} in {@code V5__create_leg.sql}: {@code ('BUY', 'SELL')}</li>
 *   <li>{@code broker_order_txn_check} in {@code V6__create_broker_order.sql}: {@code ('BUY', 'SELL')}</li>
 * </ul>
 *
 * <h2>Relationship to quantity sign</h2>
 * The {@code leg.quantity} column uses sign to indicate direction:
 * <ul>
 *   <li>SELL: quantity is negative (e.g. -50 for one Nifty lot sold short)</li>
 *   <li>BUY:  quantity is positive (e.g. +50 for one Nifty lot bought long)</li>
 * </ul>
 * The sign and the TransactionSide must always be consistent.
 * This invariant is enforced by the Leg constructor, not the database.
 */
public enum TransactionSide {

    /** Buy / Long position. */
    BUY,

    /** Sell / Short position. For the short straddle, this is always SELL. */
    SELL;

    /** Returns the opposite side (useful for calculating hedge or square-off side). */
    public TransactionSide opposite() {
        return this == BUY ? SELL : BUY;
    }
}
