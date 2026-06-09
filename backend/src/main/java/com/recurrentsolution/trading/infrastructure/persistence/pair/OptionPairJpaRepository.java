package com.recurrentsolution.trading.infrastructure.persistence.pair;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OptionPairJpaRepository extends JpaRepository<OptionPairJpaEntity, UUID> {

    List<OptionPairJpaEntity> findByRunId(UUID runId);

    Optional<OptionPairJpaEntity> findByRunIdAndPairType(UUID runId, String pairType);
}
