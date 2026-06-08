package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.PhaseSpreadConfigRequest;
import com.recurrentsolution.trading.application.dto.PhaseSpreadConfigResponse;
import com.recurrentsolution.trading.application.port.UserStrategyConfigRepository;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import com.recurrentsolution.trading.domain.strategy.config.StrategyType;
import com.recurrentsolution.trading.domain.strategy.config.UserStrategyConfig;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;

/**
 * Persists a user's strategy configuration override.
 */
@Service
public class UpdateStrategyConfigUseCase {

    private final UserStrategyConfigRepository userStrategyConfigRepository;

    public UpdateStrategyConfigUseCase(UserStrategyConfigRepository userStrategyConfigRepository) {
        this.userStrategyConfigRepository = Objects.requireNonNull(userStrategyConfigRepository);
    }

    @Transactional
    public PhaseSpreadConfigResponse updateConfig(
            UUID userId,
            StrategyType strategyType,
            PhaseSpreadConfigRequest request) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(strategyType, "strategyType must not be null");
        Objects.requireNonNull(request, "request must not be null");

        PhaseSpreadConfig config = request.toDomain();
        config.validate();

        UserStrategyConfig userConfig = UserStrategyConfig.create(userId, strategyType, config);
        userStrategyConfigRepository.save(userConfig);

        return PhaseSpreadConfigResponse.from(config);
    }
}
