package com.recurrentsolution.trading.domain.strategy.config;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/**
 * Platform default values for PHASE_SPREAD configuration.
 */
public final class PhaseSpreadConfigDefaults {

    private PhaseSpreadConfigDefaults() {}

    public static final long VERSION = 1L;

    public static PhaseSpreadConfig platformDefault() {
        return new PhaseSpreadConfig(
                50,
                15,
                300,
                4,
                new BigDecimal("10000"),
                DayOfWeek.MONDAY,
                LocalTime.of(15, 0),
                DayOfWeek.WEDNESDAY,
                LocalTime.of(15, 15),
                List.of(76, 98, 115, 134),
                150
        );
    }
}
