package com.recurrentsolution.trading.infrastructure.persistence.audit;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuditEventJpaRepository extends JpaRepository<AuditEventJpaEntity, UUID> {

    List<AuditEventJpaEntity> findByRunIdOrderByOccurredAtAsc(UUID runId);

    Optional<AuditEventJpaEntity> findTopByRunIdAndEventTypeOrderByOccurredAtDesc(UUID runId, String eventType);
}
