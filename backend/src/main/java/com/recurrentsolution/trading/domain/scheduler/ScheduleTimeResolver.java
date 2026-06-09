package com.recurrentsolution.trading.domain.scheduler;

import com.recurrentsolution.trading.shared.exception.InvalidRequestException;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Resolves strategy schedule day/time fields into absolute trigger datetimes
 * relative to a run's options expiry date.
 */
public final class ScheduleTimeResolver {

    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private ScheduleTimeResolver() {}

    public record ResolvedSchedule(ZonedDateTime entryTrigger, ZonedDateTime exitTrigger) {}

    public static ResolvedSchedule resolve(
            LocalDate expiryDate,
            DayOfWeek entryDay,
            LocalTime entryTime,
            DayOfWeek exitDay,
            LocalTime exitTime) {
        return resolve(expiryDate, entryDay, entryTime, exitDay, exitTime, IST);
    }

    public static ResolvedSchedule resolve(
            LocalDate expiryDate,
            DayOfWeek entryDay,
            LocalTime entryTime,
            DayOfWeek exitDay,
            LocalTime exitTime,
            ZoneId zone) {
        if (expiryDate == null) {
            throw new InvalidRequestException("expiryDate", "must not be null");
        }
        if (entryDay == null || entryTime == null || exitDay == null || exitTime == null) {
            throw new InvalidRequestException("schedule", "entry and exit day/time must not be null");
        }

        LocalDate entryDate = dateOnOrBefore(expiryDate, entryDay);
        LocalDate exitDate = dateOnOrBefore(expiryDate, exitDay);

        ZonedDateTime entryTrigger = ZonedDateTime.of(entryDate, entryTime, zone);
        ZonedDateTime exitTrigger = ZonedDateTime.of(exitDate, exitTime, zone);

        if (!exitTrigger.isAfter(entryTrigger)) {
            throw new InvalidRequestException(
                    "schedule",
                    "exit trigger must be after entry trigger (entry=" + entryTrigger + ", exit=" + exitTrigger + ")");
        }

        return new ResolvedSchedule(entryTrigger, exitTrigger);
    }

    public static void requireEntryNotInPast(ZonedDateTime entryTrigger, ZonedDateTime now) {
        if (!entryTrigger.isAfter(now)) {
            throw new InvalidRequestException(
                    "schedule",
                    "entry trigger is already in the past: " + entryTrigger);
        }
    }

    static LocalDate dateOnOrBefore(LocalDate expiryDate, DayOfWeek targetDay) {
        int daysBack = (expiryDate.getDayOfWeek().getValue() - targetDay.getValue() + 7) % 7;
        return expiryDate.minusDays(daysBack);
    }
}
