package com.recurrentsolution.trading.infrastructure.persistence.userstrategyconfig;

import com.recurrentsolution.trading.application.port.UserStrategyConfigRepository;
import com.recurrentsolution.trading.domain.strategy.config.StrategyType;
import com.recurrentsolution.trading.domain.strategy.config.UserStrategyConfig;
import com.recurrentsolution.trading.infrastructure.persistence.converter.PhaseSpreadConfigConverter;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Repository
public class UserStrategyConfigPersistenceAdapter implements UserStrategyConfigRepository {

    private final UserStrategyConfigJpaRepository jpaRepository;

    public UserStrategyConfigPersistenceAdapter(UserStrategyConfigJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserStrategyConfig> findByUserIdAndStrategyType(UUID userId, StrategyType strategyType) {
        UserStrategyConfigId id = new UserStrategyConfigId(userId, strategyType.name());
        return jpaRepository.findById(id).map(this::toDomain);
    }

    @Override
    @Transactional
    public void save(UserStrategyConfig config) {
        jpaRepository.save(toEntity(config));
    }

    private UserStrategyConfigJpaEntity toEntity(UserStrategyConfig config) {
        UserStrategyConfigJpaEntity entity = new UserStrategyConfigJpaEntity();
        entity.setId(new UserStrategyConfigId(config.userId(), config.strategyType().name()));
        entity.setConfigJson(PhaseSpreadConfigConverter.toJson(config.config()));
        entity.setUpdatedAt(config.updatedAt());
        return entity;
    }

    private UserStrategyConfig toDomain(UserStrategyConfigJpaEntity entity) {
        return new UserStrategyConfig(
                entity.getId().getUserId(),
                StrategyType.valueOf(entity.getId().getStrategyType()),
                PhaseSpreadConfigConverter.fromJson(entity.getConfigJson()),
                entity.getUpdatedAt()
        );
    }
}
