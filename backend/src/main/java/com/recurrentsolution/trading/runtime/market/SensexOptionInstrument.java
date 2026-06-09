package com.recurrentsolution.trading.runtime.market;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.leg.OptionType;

import java.util.Objects;

/**
 * A SENSEX option contract from the instrument master, keyed by strike and type.
 */
public record SensexOptionInstrument(
        Instrument instrument,
        Money strike,
        OptionType optionType
) {
    public SensexOptionInstrument {
        Objects.requireNonNull(instrument, "instrument");
        Objects.requireNonNull(strike, "strike");
        Objects.requireNonNull(optionType, "optionType");
    }
}
