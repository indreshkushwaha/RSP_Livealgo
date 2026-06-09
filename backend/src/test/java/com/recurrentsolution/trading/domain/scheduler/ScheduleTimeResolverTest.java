package com.recurrentsolution.trading.domain.scheduler;

import com.recurrentsolution.trading.shared.exception.InvalidRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ScheduleTimeResolver")
class ScheduleTimeResolverTest {

    @Test
    @DisplayName("resolves Monday entry and Wednesday exit relative to Thursday expiry")
    void resolvesRelativeToExpiryWeek() {
        LocalDate expiry = LocalDate.of(2026, 6, 11); // Thursday

        ScheduleTimeResolver.ResolvedSchedule schedule = ScheduleTimeResolver.resolve(
                expiry,
                DayOfWeek.MONDAY,
                LocalTime.of(15, 0),
                DayOfWeek.WEDNESDAY,
                LocalTime.of(15, 15)
        );

        assertThat(schedule.entryTrigger().toLocalDateTime().toString()).isEqualTo("2026-06-08T15:00");
        assertThat(schedule.exitTrigger().toLocalDateTime().toString()).isEqualTo("2026-06-10T15:15");
    }

    @Test
    @DisplayName("resolves when expiry falls on the exit day")
    void resolvesWhenExpiryIsExitDay() {
        LocalDate expiry = LocalDate.of(2026, 6, 10); // Wednesday

        ScheduleTimeResolver.ResolvedSchedule schedule = ScheduleTimeResolver.resolve(
                expiry,
                DayOfWeek.MONDAY,
                LocalTime.of(15, 0),
                DayOfWeek.WEDNESDAY,
                LocalTime.of(15, 15)
        );

        assertThat(schedule.entryTrigger().toLocalDateTime().toString()).isEqualTo("2026-06-08T15:00");
        assertThat(schedule.exitTrigger().toLocalDateTime().toString()).isEqualTo("2026-06-10T15:15");
    }

    @Test
    @DisplayName("rejects exit trigger that is not after entry trigger")
    void rejectsInvalidOrdering() {
        LocalDate expiry = LocalDate.of(2026, 6, 10);

        assertThatThrownBy(() -> ScheduleTimeResolver.resolve(
                expiry,
                DayOfWeek.WEDNESDAY,
                LocalTime.of(15, 15),
                DayOfWeek.MONDAY,
                LocalTime.of(15, 0)
        )).isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("exit trigger must be after entry trigger");
    }
}
