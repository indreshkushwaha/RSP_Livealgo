package com.recurrentsolution.trading.infrastructure.persistence.strategydef;

import com.recurrentsolution.trading.application.port.StrategyDefinitionRepository;
import com.recurrentsolution.trading.domain.strategy.config.StrategyDefinition;
import com.recurrentsolution.trading.domain.strategy.config.StrategyType;
import com.recurrentsolution.trading.infrastructure.persistence.converter.PhaseSpreadConfigConverter;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public class StrategyDefinitionPersistenceAdapter implements StrategyDefinitionRepository {

    private final StrategyDefinitionJpaRepository jpaRepository;

    public StrategyDefinitionPersistenceAdapter(StrategyDefinitionJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<StrategyDefinition> findByStrategyType(StrategyType strategyType) {
        return jpaRepository.findById(strategyType.name()).map(this::toDomain);
    }

    @Override
    @Transactional
    public void save(StrategyDefinition definition) {
        jpaRepository.save(toEntity(definition));
    }

    private StrategyDefinitionJpaEntity toEntity(StrategyDefinition definition) {
        StrategyDefinitionJpaEntity entity = new StrategyDefinitionJpaEntity();
        entity.setStrategyType(definition.strategyType().name());
        entity.setVersion(definition.version());
        entity.setConfigJson(PhaseSpreadConfigConverter.toJson(definition.config()));
        entity.setCreatedAt(definition.createdAt());
        entity.setUpdatedAt(definition.updatedAt());
        return entity;
    }

    private StrategyDefinition toDomain(StrategyDefinitionJpaEntity entity) {
        return new StrategyDefinition(
                StrategyType.valueOf(entity.getStrategyType()),
                entity.getVersion(),
                PhaseSpreadConfigConverter.fromJson(entity.getConfigJson()),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
