package com.recurrentsolution.trading.domain.order;

/**
 * Type of a broker order — how it is executed on the exchange.
 *
 * <h2>Database Contract</h2>
 * Values match the {@code broker_order_type_check} CHECK constraint
 * in migration {@code V6__create_broker_order.sql}: {@code ('MARKET', 'LIMIT', 'SL', 'SL_M')}.
 *
 * <h2>Usage in Short Straddle</h2>
 * Entry orders are always {@code MARKET} — we want immediate execution at ATM strike,
 * not a limit price that might miss the fill. Slippage is acceptable; missed entry is not.
 * Stop-loss orders ({@code SL_M}) may be used for automated risk management in future phases.
 */
public enum OrderType {

    /**
     * Market order — execute at the best available price immediately.
     * No price guarantee. Used for all straddle entry and exit orders.
     */
    MARKET,

    /**
     * Limit order — execute at the specified price or better.
     * May not fill if the market moves away from the limit price.
     */
    LIMIT,

    /**
     * Stop-Loss order — triggers a limit order when a trigger price is hit.
     * Used for automated hedging strategies.
     */
    SL,

    /**
     * Stop-Loss Market order — triggers a market order when a trigger price is hit.
     * Guarantees execution once triggered, unlike SL which may miss the fill.
     */
    SL_M
}
