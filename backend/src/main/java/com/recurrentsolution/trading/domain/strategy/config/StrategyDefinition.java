package com.recurrentsolution.trading.domain.strategy.config;

import java.time.Instant;
import java.util.Objects;

/**
 * Platform-level default configuration for a strategy type.
 */
public final class StrategyDefinition {

    private final StrategyType strategyType;
    private final long version;
    private final PhaseSpreadConfig config;
    private final Instant createdAt;
    private final Instant updatedAt;

    public StrategyDefinition(
            StrategyType strategyType,
            long version,
            PhaseSpreadConfig config,
            Instant createdAt,
            Instant updatedAt) {
        this.strategyType = Objects.requireNonNull(strategyType, "strategyType must not be null");
        this.version = version;
        this.config = Objects.requireNonNull(config, "config must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public StrategyType strategyType() { return strategyType; }
    public long version() { return version; }
    public PhaseSpreadConfig config() { return config; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }
}
