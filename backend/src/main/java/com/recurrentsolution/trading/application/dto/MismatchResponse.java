package com.recurrentsolution.trading.application.dto;

import com.recurrentsolution.trading.domain.reconciliation.Mismatch;
import com.recurrentsolution.trading.domain.reconciliation.MismatchType;

import java.util.UUID;

/** API view of a single reconciliation mismatch. */
public record MismatchResponse(
        MismatchType type,
        String description,
        UUID legId,
        String brokerOrderId
) {
    public static MismatchResponse from(Mismatch mismatch) {
        return new MismatchResponse(
                mismatch.type(),
                mismatch.description(),
                mismatch.legId(),
                mismatch.brokerOrderId()
        );
    }
}
