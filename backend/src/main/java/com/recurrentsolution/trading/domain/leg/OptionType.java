package com.recurrentsolution.trading.domain.leg;

/**
 * Option type — Call (CE) or Put (PE).
 *
 * <h2>Database Contract</h2>
 * Values match the {@code leg_option_type_check} CHECK constraint
 * in migration {@code V5__create_leg.sql}: {@code ('CE', 'PE')}.
 *
 * <h2>Trading semantics for Short Straddle</h2>
 * In a Nifty ATM Short Straddle:
 *   <ul>
 *     <li>CE leg: SELL Call at ATM strike — profits if market stays flat or falls</li>
 *     <li>PE leg: SELL Put at ATM strike — profits if market stays flat or rises</li>
 *   </ul>
 * The combined premium collected is the maximum profit.
 */
public enum OptionType {

    /** Call option — right to BUY the underlying at the strike price. */
    CE("Call"),

    /** Put option — right to SELL the underlying at the strike price. */
    PE("Put");

    private final String displayName;

    OptionType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
