package com.recurrentsolution.trading.application.dto;

import com.recurrentsolution.trading.domain.pair.OptionPair;
import com.recurrentsolution.trading.domain.pair.PairStatus;
import com.recurrentsolution.trading.domain.pair.PairType;

import java.time.Instant;
import java.util.UUID;

/** Detail view of a phase-spread {@link OptionPair} (CE/PE) for the Run Detail page. */
public record OptionPairResponse(
        UUID       id,
        PairType   pairType,
        PairStatus status,
        int        phase,
        UUID       shortLegId,
        UUID       longLegId,
        Instant    createdAt,
        Instant    updatedAt
) {
    public static OptionPairResponse from(OptionPair pair) {
        return new OptionPairResponse(
            pair.id(),
            pair.pairType(),
            pair.status(),
            pair.phase(),
            pair.shortLegId(),
            pair.longLegId(),
            pair.createdAt(),
            pair.updatedAt()
        );
    }
}
