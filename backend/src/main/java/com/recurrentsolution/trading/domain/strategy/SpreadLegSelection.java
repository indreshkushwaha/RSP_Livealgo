package com.recurrentsolution.trading.domain.strategy;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.leg.OptionType;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Four resolved option legs ready for spread entry order placement.
 */
public record SpreadLegSelection(
        ResolvedLeg shortCe,
        ResolvedLeg longCe,
        ResolvedLeg shortPe,
        ResolvedLeg longPe
) {
    public SpreadLegSelection {
        Objects.requireNonNull(shortCe, "shortCe");
        Objects.requireNonNull(longCe, "longCe");
        Objects.requireNonNull(shortPe, "shortPe");
        Objects.requireNonNull(longPe, "longPe");
    }

    public record ResolvedLeg(
            Instrument instrument,
            Money strike,
            OptionType optionType,
            boolean isBuy
    ) {
        public ResolvedLeg {
            Objects.requireNonNull(instrument, "instrument");
            Objects.requireNonNull(strike, "strike");
            Objects.requireNonNull(optionType, "optionType");
        }
    }
}
