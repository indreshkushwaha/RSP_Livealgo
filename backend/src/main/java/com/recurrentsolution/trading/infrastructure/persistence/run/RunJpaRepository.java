package com.recurrentsolution.trading.infrastructure.persistence.run;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface RunJpaRepository extends JpaRepository<RunJpaEntity, UUID> {

    List<RunJpaEntity> findAllByOrderByCreatedAtDesc();

    List<RunJpaEntity> findByStatusIn(List<String> statuses);

    boolean existsByStatus(String status);
}
