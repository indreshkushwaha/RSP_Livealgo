package com.recurrentsolution.trading.application.dto;

import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/**
 * Request body for updating PHASE_SPREAD strategy configuration.
 */
public record PhaseSpreadConfigRequest(
        @NotNull @Positive Integer targetPremium,
        @NotNull @Positive Integer premiumTolerance,
        @NotNull @Positive Integer hedgeDistance,
        @NotNull @Positive Integer maxAdjustments,
        @NotNull @Positive BigDecimal stoplossAmount,
        @Positive BigDecimal targetProfitAmount,
        @NotNull DayOfWeek entryDay,
        @NotNull LocalTime entryTime,
        @NotNull DayOfWeek exitDay,
        @NotNull LocalTime exitTime,
        @NotEmpty @Size(min = 4, max = 4) List<@NotNull @Positive Integer> triggers,
        @NotNull @Positive Integer finalTrigger
) {
    public PhaseSpreadConfig toDomain() {
        return new PhaseSpreadConfig(
                targetPremium,
                premiumTolerance,
                hedgeDistance,
                maxAdjustments,
                stoplossAmount,
                targetProfitAmount,
                entryDay,
                entryTime,
                exitDay,
                exitTime,
                triggers,
                finalTrigger
        );
    }
}
