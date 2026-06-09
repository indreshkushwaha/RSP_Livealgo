package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.application.usecase.GetStrategyConfigUseCase;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import com.recurrentsolution.trading.domain.strategy.config.StrategyType;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.UUID;

/**
 * Prepares immutable configuration snapshots for run creation.
 *
 * <p>Used by {@code CreateRunUseCase} to freeze strategy config at run creation time.</p>
 */
@Service
public class StrategySnapshotService {

    private final GetStrategyConfigUseCase getStrategyConfigUseCase;

    public StrategySnapshotService(GetStrategyConfigUseCase getStrategyConfigUseCase) {
        this.getStrategyConfigUseCase = Objects.requireNonNull(getStrategyConfigUseCase);
    }

    /**
     * Resolves the effective config for the user and returns a deep copy snapshot.
     */
    public PhaseSpreadConfig createSnapshot(UUID userId, StrategyType strategyType) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(strategyType, "strategyType must not be null");

        PhaseSpreadConfig effective = getStrategyConfigUseCase.getEffectiveConfig(userId, strategyType);
        return effective.deepCopy();
    }
}
