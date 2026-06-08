package com.recurrentsolution.trading.domain.strategy.config;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Per-user override of strategy configuration.
 */
public final class UserStrategyConfig {

    private final UUID userId;
    private final StrategyType strategyType;
    private final PhaseSpreadConfig config;
    private final Instant updatedAt;

    public UserStrategyConfig(
            UUID userId,
            StrategyType strategyType,
            PhaseSpreadConfig config,
            Instant updatedAt) {
        this.userId = Objects.requireNonNull(userId, "userId must not be null");
        this.strategyType = Objects.requireNonNull(strategyType, "strategyType must not be null");
        this.config = Objects.requireNonNull(config, "config must not be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public UUID userId() { return userId; }
    public StrategyType strategyType() { return strategyType; }
    public PhaseSpreadConfig config() { return config; }
    public Instant updatedAt() { return updatedAt; }

    public static UserStrategyConfig create(UUID userId, StrategyType strategyType, PhaseSpreadConfig config) {
        return new UserStrategyConfig(userId, strategyType, config, Instant.now());
    }
}
