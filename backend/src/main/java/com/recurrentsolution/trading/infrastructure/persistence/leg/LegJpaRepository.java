package com.recurrentsolution.trading.infrastructure.persistence.leg;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LegJpaRepository extends JpaRepository<LegJpaEntity, UUID> {

    List<LegJpaEntity> findByRunIdOrderByLegNumberAsc(UUID runId);

    List<LegJpaEntity> findByStatus(String status);
}
