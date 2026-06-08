package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.port.StrategyDefinitionRepository;
import com.recurrentsolution.trading.application.port.UserStrategyConfigRepository;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import com.recurrentsolution.trading.domain.strategy.config.StrategyType;
import com.recurrentsolution.trading.shared.exception.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;

/**
 * Resolves the effective strategy configuration for a user.
 *
 * <p>Hierarchy: user override → platform default.</p>
 */
@Service
public class GetStrategyConfigUseCase {

    private final UserStrategyConfigRepository userStrategyConfigRepository;
    private final StrategyDefinitionRepository strategyDefinitionRepository;

    public GetStrategyConfigUseCase(
            UserStrategyConfigRepository userStrategyConfigRepository,
            StrategyDefinitionRepository strategyDefinitionRepository) {
        this.userStrategyConfigRepository = Objects.requireNonNull(userStrategyConfigRepository);
        this.strategyDefinitionRepository = Objects.requireNonNull(strategyDefinitionRepository);
    }

    @Transactional(readOnly = true)
    public PhaseSpreadConfig getEffectiveConfig(UUID userId, StrategyType strategyType) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(strategyType, "strategyType must not be null");

        return userStrategyConfigRepository.findByUserIdAndStrategyType(userId, strategyType)
                .map(config -> config.config())
                .orElseGet(() -> loadSystemDefault(strategyType));
    }

    private PhaseSpreadConfig loadSystemDefault(StrategyType strategyType) {
        return strategyDefinitionRepository.findByStrategyType(strategyType)
                .map(definition -> definition.config())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Strategy definition not found for type: " + strategyType));
    }
}
