package com.recurrentsolution.trading.application.dto;

import com.recurrentsolution.trading.domain.strategy.StrategyNames;
import com.recurrentsolution.trading.shared.exception.InvalidRequestException;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * CreateRunRequest — inbound DTO for creating a new Run.
 */
public record CreateRunRequest(
        String     strategy,
        String     strategyName,
        String     targetInstrument,
        LocalDate  expiryDate,
        BigDecimal maxLossLimit,
        Integer    lotSize,
        Integer    quantityPerLot,
        BigDecimal margin
) {

    public String resolvedStrategyName() {
        String name = strategy != null && !strategy.isBlank() ? strategy : strategyName;
        if (name == null || name.isBlank()) {
            throw new InvalidRequestException("strategyName", "must be specified");
        }
        return StrategyNames.resolve(name);
    }

    public String normalizedTargetInstrument() {
        if (targetInstrument == null || targetInstrument.isBlank()) {
            throw new InvalidRequestException("targetInstrument", "must not be blank");
        }
        return targetInstrument.strip().toUpperCase();
    }

    public LocalDate validatedExpiryDate() {
        if (expiryDate == null) {
            throw new InvalidRequestException("expiryDate", "must not be null");
        }
        if (expiryDate.isBefore(LocalDate.now())) {
            throw new InvalidRequestException("expiryDate", "must not be in the past");
        }
        return expiryDate;
    }

    public BigDecimal validatedMaxLossLimit() {
        if (maxLossLimit == null || maxLossLimit.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidRequestException("maxLossLimit", "must be positive");
        }
        return maxLossLimit;
    }

    public int validatedLotSize() {
        if (lotSize == null || lotSize <= 0) {
            throw new InvalidRequestException("lotSize", "must be greater than 0");
        }
        return lotSize;
    }

    public int validatedQuantityPerLot() {
        if (quantityPerLot == null || quantityPerLot <= 0) {
            throw new InvalidRequestException("quantityPerLot", "must be greater than 0");
        }
        return quantityPerLot;
    }

    public BigDecimal validatedMargin() {
        if (margin == null) {
            return null;
        }
        if (margin.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidRequestException("margin", "must be positive");
        }
        return margin;
    }
}
