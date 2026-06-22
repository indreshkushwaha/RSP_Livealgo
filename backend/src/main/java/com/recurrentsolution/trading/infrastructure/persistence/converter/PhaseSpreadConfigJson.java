package com.recurrentsolution.trading.infrastructure.persistence.converter;

import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/**
 * Infrastructure-only JSON shape for {@link PhaseSpreadConfig} persistence.
 * Keeps Jackson concerns out of the domain layer.
 */
record PhaseSpreadConfigJson(
        Integer targetPremium,
        Integer premiumTolerance,
        Integer hedgeDistance,
        Integer maxAdjustments,
        BigDecimal stoplossAmount,
        BigDecimal targetProfitAmount,
        DayOfWeek entryDay,
        LocalTime entryTime,
        DayOfWeek exitDay,
        LocalTime exitTime,
        List<Integer> triggers,
        Integer finalTrigger
) {
    static PhaseSpreadConfigJson fromDomain(PhaseSpreadConfig config) {
        return new PhaseSpreadConfigJson(
                config.targetPremium(),
                config.premiumTolerance(),
                config.hedgeDistance(),
                config.maxAdjustments(),
                config.stoplossAmount(),
                config.targetProfitAmount(),
                config.entryDay(),
                config.entryTime(),
                config.exitDay(),
                config.exitTime(),
                config.triggers(),
                config.finalTrigger()
        );
    }

    PhaseSpreadConfig toDomain() {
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
