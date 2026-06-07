package com.recurrentsolution.trading.infrastructure.persistence.run;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RunStateJpaRepository extends JpaRepository<RunStateJpaEntity, UUID> {

    List<RunStateJpaEntity> findByRunIdOrderByTransitionedAtAsc(UUID runId);
}
