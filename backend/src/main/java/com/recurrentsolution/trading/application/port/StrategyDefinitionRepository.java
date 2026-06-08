package com.recurrentsolution.trading.application.port;

import com.recurrentsolution.trading.domain.strategy.config.StrategyDefinition;
import com.recurrentsolution.trading.domain.strategy.config.StrategyType;

import java.util.Optional;

/**
 * Outbound port for platform-level strategy definitions.
 */
public interface StrategyDefinitionRepository {

    Optional<StrategyDefinition> findByStrategyType(StrategyType strategyType);

    void save(StrategyDefinition definition);
}
