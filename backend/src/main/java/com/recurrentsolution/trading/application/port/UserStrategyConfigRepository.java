package com.recurrentsolution.trading.application.port;

import com.recurrentsolution.trading.domain.strategy.config.StrategyType;
import com.recurrentsolution.trading.domain.strategy.config.UserStrategyConfig;

import java.util.Optional;
import java.util.UUID;

/**
 * Outbound port for per-user strategy configuration overrides.
 */
public interface UserStrategyConfigRepository {

    Optional<UserStrategyConfig> findByUserIdAndStrategyType(UUID userId, StrategyType strategyType);

    void save(UserStrategyConfig config);
}
