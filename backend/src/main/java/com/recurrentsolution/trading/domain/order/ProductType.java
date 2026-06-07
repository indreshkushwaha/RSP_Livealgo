package com.recurrentsolution.trading.domain.order;

/**
 * Broker product type — determines how the position is margined and settled.
 *
 * <h2>Database Contract</h2>
 * Values match the {@code broker_order_product_check} CHECK constraint
 * in migration {@code V6__create_broker_order.sql}: {@code ('MIS', 'NRML', 'CNC')}.
 *
 * <h2>Usage in Short Straddle</h2>
 * All straddle orders use {@code MIS} (Margin Intraday Square-off).
 * Zerodha automatically squares off all MIS positions at 15:15 IST if still open.
 * This is a safety net — our strategy should exit well before market close.
 *
 * <h2>Important</h2>
 * Never use {@code CNC} (Cash and Carry) for options — CNC is for equity delivery only.
 * Using the wrong product type causes order rejection at the exchange.
 */
public enum ProductType {

    /**
     * Margin Intraday Square-off.
     * Higher leverage, must be squared off before end of trading day.
     * Zerodha auto-squares at 15:15 IST if still open.
     * Used for all intraday options trades.
     */
    MIS,

    /**
     * Normal — for overnight / carry-forward positions.
     * Lower leverage than MIS. Not used for intraday straddle strategies.
     */
    NRML,

    /**
     * Cash and Carry — equity delivery only.
     * Must NOT be used for options or futures.
     */
    CNC
}
