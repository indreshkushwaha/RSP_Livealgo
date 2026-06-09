package com.recurrentsolution.trading.domain.strategy;

import com.recurrentsolution.trading.domain.strategy.SpreadLegSelection.ResolvedLeg;

import java.util.Objects;

/** Two resolved legs (short + long) for one side of the spread. */
public record PairLegSelection(ResolvedLeg shortLeg, ResolvedLeg longLeg) {
    public PairLegSelection {
        Objects.requireNonNull(shortLeg, "shortLeg");
        Objects.requireNonNull(longLeg, "longLeg");
    }
}
