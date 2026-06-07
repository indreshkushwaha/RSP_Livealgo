package com.recurrentsolution.trading.domain.strategy;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.leg.LegStatus;
import com.recurrentsolution.trading.domain.leg.OptionType;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * EnterSpreadAction — the strategy wants to place entry orders for a set of legs.
 *
 * <h2>When is this returned?</h2>
 * The strategy evaluates entry conditions (e.g. VIX below threshold, premium within
 * target range) on every tick while the Run is in {@code AWAITING_ENTRY} state.
 * When all conditions are satisfied, it returns this action.
 *
 * <h2>What does the RunOrchestrator do with it?</h2>
 * <ol>
 *   <li>Validates the Run is in {@code AWAITING_ENTRY} state (ignores if not)</li>
 *   <li>Transitions Run to {@code ACTIVE}</li>
 *   <li>For each {@link LegDefinition}, calls the broker to place a MARKET/LIMIT buy/sell</li>
 *   <li>Records a {@code BrokerOrder} for each placement</li>
 * </ol>
 *
 * <h2>Why does this action carry LegDefinitions?</h2>
 * The strategy knows <em>which strikes to enter at the time of entry</em>.
 * The legs are defined dynamically based on market conditions at the entry tick —
 * the specific strikes cannot always be determined at run creation time.
 */
public record EnterSpreadAction(List<LegDefinition> legs) implements StrategyAction {

    public EnterSpreadAction {
        Objects.requireNonNull(legs, "legs must not be null");
        if (legs.isEmpty()) throw new IllegalArgumentException("EnterSpreadAction must have at least one leg");
        legs = List.copyOf(legs);
    }

    /**
     * Defines a single leg that the strategy wants to enter.
     *
     * @param instrument  the specific option contract to trade
     * @param optionType  CE or PE
     * @param isBuy       true = buy (long), false = sell (short/write)
     * @param quantity    total quantity (lots × quantity_per_lot, already resolved by strategy)
     * @param strikePrice the option strike price
     * @param expiryDate  the option expiry date
     */
    public record LegDefinition(
            Instrument instrument,
            OptionType  optionType,
            boolean     isBuy,
            int         quantity,
            Money       strikePrice,
            LocalDate   expiryDate
    ) {
        public LegDefinition {
            Objects.requireNonNull(instrument,   "instrument must not be null");
            Objects.requireNonNull(optionType,   "optionType must not be null");
            Objects.requireNonNull(strikePrice,  "strikePrice must not be null");
            Objects.requireNonNull(expiryDate,   "expiryDate must not be null");
            if (quantity <= 0) throw new IllegalArgumentException("quantity must be positive, got: " + quantity);
        }
    }
}
