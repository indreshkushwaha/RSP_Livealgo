package com.recurrentsolution.trading.application.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * CreateRunRequest — inbound DTO for creating a new Run.
 *
 * <h2>Why a DTO and not the Run domain object directly?</h2>
 * The REST controller receives JSON. The domain's {@link com.recurrentsolution.trading.domain.run.Run}
 * object is not JSON-serialisable (no public setters, complex construction).
 * The DTO is a plain data holder — validation annotations live here,
 * not in the domain model.
 *
 * <h2>Why BigDecimal for maxLossLimit?</h2>
 * JSON deserialises numbers as BigDecimal via Jackson when configured.
 * The use case converts this to {@link com.recurrentsolution.trading.domain.common.Money}.
 */
public record CreateRunRequest(
        String     strategyName,
        String     targetInstrument,
        LocalDate  expiryDate,
        BigDecimal maxLossLimit,
        int        lotSize,
        int        quantityPerLot
) {
    public CreateRunRequest {
        if (strategyName == null || strategyName.isBlank())
            throw new IllegalArgumentException("strategyName must not be blank");
        if (targetInstrument == null || targetInstrument.isBlank())
            throw new IllegalArgumentException("targetInstrument must not be blank");
        if (expiryDate == null)
            throw new IllegalArgumentException("expiryDate must not be null");
        if (maxLossLimit == null || maxLossLimit.compareTo(BigDecimal.ZERO) <= 0)
            throw new IllegalArgumentException("maxLossLimit must be positive");
        if (lotSize <= 0)
            throw new IllegalArgumentException("lotSize must be > 0");
        if (quantityPerLot <= 0)
            throw new IllegalArgumentException("quantityPerLot must be > 0");
    }
}
