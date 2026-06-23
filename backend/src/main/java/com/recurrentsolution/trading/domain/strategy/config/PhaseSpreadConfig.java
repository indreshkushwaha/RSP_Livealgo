package com.recurrentsolution.trading.domain.strategy.config;

import com.recurrentsolution.trading.shared.exception.InvalidRequestException;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Configuration parameters for the PHASE_SPREAD strategy.
 *
 * <p>Pure domain object — no framework annotations. Validation is enforced via
 * {@link #validate()} before persistence or snapshot creation.</p>
 */
public final class PhaseSpreadConfig {

    private final Integer targetPremium;
    private final Integer premiumTolerance;
    private final Integer hedgeDistance;
    private final Integer maxAdjustments;
    private final BigDecimal stoplossAmount;
    /** Optional take-profit target; when net P&L reaches this the run squares off. Null = disabled. */
    private final BigDecimal targetProfitAmount;
    private final DayOfWeek entryDay;
    private final LocalTime entryTime;
    private final DayOfWeek exitDay;
    private final LocalTime exitTime;
    private final List<Integer> triggers;
    private final Integer finalTrigger;

    /** Backward-compatible constructor without a target profit (defaults to disabled). */
    public PhaseSpreadConfig(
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
            Integer finalTrigger) {
        this(targetPremium, premiumTolerance, hedgeDistance, maxAdjustments,
                stoplossAmount, null, entryDay, entryTime, exitDay, exitTime,
                triggers, finalTrigger);
    }

    public PhaseSpreadConfig(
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
            Integer finalTrigger) {
        this.targetPremium = targetPremium;
        this.premiumTolerance = premiumTolerance;
        this.hedgeDistance = hedgeDistance;
        this.maxAdjustments = maxAdjustments;
        this.stoplossAmount = stoplossAmount;
        this.targetProfitAmount = targetProfitAmount;
        this.entryDay = entryDay;
        this.entryTime = entryTime;
        this.exitDay = exitDay;
        this.exitTime = exitTime;
        this.triggers = triggers == null ? List.of() : List.copyOf(triggers);
        this.finalTrigger = finalTrigger;
    }

    public Integer targetPremium() { return targetPremium; }
    public Integer premiumTolerance() { return premiumTolerance; }
    public Integer hedgeDistance() { return hedgeDistance; }
    public Integer maxAdjustments() { return maxAdjustments; }
    public BigDecimal stoplossAmount() { return stoplossAmount; }
    public BigDecimal targetProfitAmount() { return targetProfitAmount; }
    public DayOfWeek entryDay() { return entryDay; }
    public LocalTime entryTime() { return entryTime; }
    public DayOfWeek exitDay() { return exitDay; }
    public LocalTime exitTime() { return exitTime; }
    public List<Integer> triggers() { return triggers; }
    public Integer finalTrigger() { return finalTrigger; }

    /**
     * Validates all business rules. Throws {@link InvalidRequestException} on violation.
     */
    public void validate() {
        requirePositive(targetPremium, "targetPremium");
        requirePositive(premiumTolerance, "premiumTolerance");
        requirePositive(hedgeDistance, "hedgeDistance");
        requirePositive(maxAdjustments, "maxAdjustments");

        if (stoplossAmount == null || stoplossAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidRequestException("stoplossAmount", "must be greater than 0");
        }
        if (targetProfitAmount != null && targetProfitAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidRequestException("targetProfitAmount", "must be greater than 0 when set");
        }
        if (entryDay == null) {
            throw new InvalidRequestException("entryDay", "must not be null");
        }
        if (entryTime == null) {
            throw new InvalidRequestException("entryTime", "must not be null");
        }
        if (exitDay == null) {
            throw new InvalidRequestException("exitDay", "must not be null");
        }
        if (exitTime == null) {
            throw new InvalidRequestException("exitTime", "must not be null");
        }
        if (triggers == null || triggers.size() != maxAdjustments) {
            throw new InvalidRequestException("triggers",
                    "must contain exactly maxAdjustments (" + maxAdjustments + ") values");
        }
        if (finalTrigger == null) {
            throw new InvalidRequestException("finalTrigger", "must not be null");
        }

        int t1 = triggers.get(0);
        int t2 = triggers.get(1);
        int t3 = triggers.get(2);
        int t4 = triggers.get(3);

        if (!(t1 < t2 && t2 < t3 && t3 < t4)) {
            throw new InvalidRequestException("triggers", "must be strictly ascending: trigger1 < trigger2 < trigger3 < trigger4");
        }
        if (finalTrigger <= t4) {
            throw new InvalidRequestException("finalTrigger", "must be greater than trigger4 (" + t4 + ")");
        }
    }

    /**
     * Returns an independent copy suitable for immutable run snapshots.
     */
    public PhaseSpreadConfig deepCopy() {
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
                new ArrayList<>(triggers),
                finalTrigger
        );
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PhaseSpreadConfig that)) return false;
        return Objects.equals(targetPremium, that.targetPremium)
                && Objects.equals(premiumTolerance, that.premiumTolerance)
                && Objects.equals(hedgeDistance, that.hedgeDistance)
                && Objects.equals(maxAdjustments, that.maxAdjustments)
                && Objects.equals(stoplossAmount, that.stoplossAmount)
                && Objects.equals(targetProfitAmount, that.targetProfitAmount)
                && entryDay == that.entryDay
                && Objects.equals(entryTime, that.entryTime)
                && exitDay == that.exitDay
                && Objects.equals(exitTime, that.exitTime)
                && Objects.equals(triggers, that.triggers)
                && Objects.equals(finalTrigger, that.finalTrigger);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                targetPremium, premiumTolerance, hedgeDistance, maxAdjustments,
                stoplossAmount, targetProfitAmount, entryDay, entryTime, exitDay, exitTime,
                triggers, finalTrigger
        );
    }

    private static void requirePositive(Integer value, String field) {
        if (value == null || value <= 0) {
            throw new InvalidRequestException(field, "must be greater than 0");
        }
    }
}
