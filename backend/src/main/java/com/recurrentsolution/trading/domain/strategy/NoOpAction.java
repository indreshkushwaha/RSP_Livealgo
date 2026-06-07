package com.recurrentsolution.trading.domain.strategy;

/**
 * NoOpAction — the strategy has evaluated the market and decided to take no action.
 *
 * <p>This is the most common result. On the vast majority of ticks, the strategy
 * monitors conditions but determines that the entry/exit criteria are not yet met.</p>
 *
 * <p>A singleton instance is provided via {@link #INSTANCE} to avoid allocating a
 * new object on every tick (which could be thousands per second).</p>
 */
public record NoOpAction() implements StrategyAction {

    /** Reusable singleton — use this instead of {@code new NoOpAction()}. */
    public static final NoOpAction INSTANCE = new NoOpAction();
}
