package com.recurrentsolution.trading.domain.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Money — an immutable value object representing an exact monetary amount in INR.
 *
 * <h2>Why a dedicated Money class instead of BigDecimal?</h2>
 * <p>A raw {@code BigDecimal} is just a number — it carries no domain meaning.
 * {@code Money} makes the intent explicit: this value is a monetary amount,
 * it is always in INR, it is always rounded to 2 decimal places, and arithmetic
 * on it produces another {@code Money}, not an arbitrary decimal.</p>
 *
 * <h2>Immutability guarantee</h2>
 * All operations return a NEW {@code Money} instance. This means a {@code Run}'s
 * {@code realisedPnl} field can be passed to other components without defensive
 * copying — callers cannot mutate the Run's state by holding a reference.
 *
 * <h2>Scale enforcement</h2>
 * All values are stored at exactly 2 decimal places (paise precision),
 * using {@code HALF_UP} rounding. This matches the {@code NUMERIC(15,2)} columns
 * in the Flyway schema and prevents scale drift across arithmetic operations.
 *
 * <h2>Architecture note</h2>
 * ZERO Spring/JPA imports. JPA maps this via {@code @Embedded} in the
 * infrastructure layer — the domain layer never knows about JPA annotations.
 */
public final class Money {

    public static final Money ZERO = new Money(BigDecimal.ZERO);

    private final BigDecimal amount;

    private Money(BigDecimal amount) {
        Objects.requireNonNull(amount, "Money amount must not be null");
        this.amount = amount.setScale(2, RoundingMode.HALF_UP);
    }

    // ── Factory methods ──────────────────────────────────────────────

    /** Create Money from a BigDecimal value. */
    public static Money of(BigDecimal amount) {
        return new Money(amount);
    }

    /** Create Money from a long value (e.g. 15000 → ₹15,000.00). */
    public static Money of(long amount) {
        return new Money(BigDecimal.valueOf(amount));
    }

    /** Create Money from a double — use sparingly, only for display/test purposes. */
    public static Money of(double amount) {
        return new Money(BigDecimal.valueOf(amount));
    }

    /** Parse Money from a String — used when deserialising from database strings. */
    public static Money of(String amount) {
        return new Money(new BigDecimal(amount));
    }

    // ── Arithmetic ───────────────────────────────────────────────────

    /** Returns a new Money that is this + other. */
    public Money add(Money other) {
        return new Money(this.amount.add(other.amount));
    }

    /** Returns a new Money that is this - other. */
    public Money subtract(Money other) {
        return new Money(this.amount.subtract(other.amount));
    }

    /** Returns a new Money that is this × multiplier (e.g. price × quantity). */
    public Money multiply(int multiplier) {
        return new Money(this.amount.multiply(BigDecimal.valueOf(multiplier)));
    }

    /** Returns a new Money that is this × multiplier. */
    public Money multiply(BigDecimal multiplier) {
        return new Money(this.amount.multiply(multiplier));
    }

    /** Returns a new Money that negates this amount (profit → loss, vice versa). */
    public Money negate() {
        return new Money(this.amount.negate());
    }

    /** Returns the absolute value. */
    public Money abs() {
        return new Money(this.amount.abs());
    }

    // ── Comparison ───────────────────────────────────────────────────

    public boolean isPositive() {
        return amount.compareTo(BigDecimal.ZERO) > 0;
    }

    public boolean isNegative() {
        return amount.compareTo(BigDecimal.ZERO) < 0;
    }

    public boolean isZero() {
        return amount.compareTo(BigDecimal.ZERO) == 0;
    }

    public boolean isGreaterThan(Money other) {
        return amount.compareTo(other.amount) > 0;
    }

    public boolean isLessThan(Money other) {
        return amount.compareTo(other.amount) < 0;
    }

    public boolean isGreaterThanOrEqualTo(Money other) {
        return amount.compareTo(other.amount) >= 0;
    }

    public boolean isLessThanOrEqualTo(Money other) {
        return amount.compareTo(other.amount) <= 0;
    }

    // ── Accessors ────────────────────────────────────────────────────

    /** Returns the underlying BigDecimal. Use only when absolutely necessary. */
    public BigDecimal amount() {
        return amount;
    }

    // ── Object contract ──────────────────────────────────────────────

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Money money)) return false;
        // Use compareTo for equality — ignores trailing zeros (100.00 == 100.0)
        return amount.compareTo(money.amount) == 0;
    }

    @Override
    public int hashCode() {
        return amount.stripTrailingZeros().hashCode();
    }

    @Override
    public String toString() {
        return "₹" + amount.toPlainString();
    }
}
