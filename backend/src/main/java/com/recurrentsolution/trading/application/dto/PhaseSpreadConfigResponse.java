package com.recurrentsolution.trading.application.dto;

import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/**
 * API response for PHASE_SPREAD strategy configuration.
 */
public record PhaseSpreadConfigResponse(
        Integer targetPremium,
        Integer premiumTolerance,
        Integer hedgeDistance,
        Integer maxAdjustments,
        BigDecimal stoplossAmount,
        DayOfWeek entryDay,
        LocalTime entryTime,
        DayOfWeek exitDay,
        LocalTime exitTime,
        List<Integer> triggers,
        Integer finalTrigger
) {
    public static PhaseSpreadConfigResponse from(PhaseSpreadConfig config) {
        return new PhaseSpreadConfigResponse(
                config.targetPremium(),
                config.premiumTolerance(),
                config.hedgeDistance(),
                config.maxAdjustments(),
                config.stoplossAmount(),
                config.entryDay(),
                config.entryTime(),
                config.exitDay(),
                config.exitTime(),
                config.triggers(),
                config.finalTrigger()
        );
    }
}
