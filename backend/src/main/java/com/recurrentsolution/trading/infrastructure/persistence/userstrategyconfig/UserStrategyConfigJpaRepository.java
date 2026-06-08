package com.recurrentsolution.trading.infrastructure.persistence.userstrategyconfig;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface UserStrategyConfigJpaRepository
        extends JpaRepository<UserStrategyConfigJpaEntity, UserStrategyConfigId> {

    boolean existsByIdUserIdAndIdStrategyType(UUID userId, String strategyType);
}
