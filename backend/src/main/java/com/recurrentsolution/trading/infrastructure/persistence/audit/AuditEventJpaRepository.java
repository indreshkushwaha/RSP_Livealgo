package com.recurrentsolution.trading.infrastructure.persistence.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuditEventJpaRepository extends JpaRepository<AuditEventJpaEntity, UUID> {

    List<AuditEventJpaEntity> findByRunIdOrderByOccurredAtAsc(UUID runId);

    Optional<AuditEventJpaEntity> findTopByRunIdAndEventTypeOrderByOccurredAtDesc(UUID runId, String eventType);

    /**
     * Global paginated audit log with optional severity and free-text search filters.
     * The {@code search} term is matched against message, eventType, and source.
     * Pass {@code null} for either filter to skip it.
     *
     * Uses native SQL with explicit VARCHAR casts to avoid Hibernate passing
     * null parameters as bytea (which PostgreSQL rejects with "lower(bytea)" error).
     */
    @Query(value = """
        SELECT * FROM audit_event e
        WHERE (CAST(:severity AS VARCHAR) IS NULL OR e.severity = :severity)
          AND (CAST(:search AS VARCHAR) IS NULL
               OR LOWER(e.message)    LIKE LOWER(CONCAT('%', :search, '%'))
               OR LOWER(e.event_type) LIKE LOWER(CONCAT('%', :search, '%'))
               OR LOWER(e.source)     LIKE LOWER(CONCAT('%', :search, '%')))
        ORDER BY e.occurred_at DESC
        """,
        countQuery = """
        SELECT COUNT(*) FROM audit_event e
        WHERE (CAST(:severity AS VARCHAR) IS NULL OR e.severity = :severity)
          AND (CAST(:search AS VARCHAR) IS NULL
               OR LOWER(e.message)    LIKE LOWER(CONCAT('%', :search, '%'))
               OR LOWER(e.event_type) LIKE LOWER(CONCAT('%', :search, '%'))
               OR LOWER(e.source)     LIKE LOWER(CONCAT('%', :search, '%')))
        """,
        nativeQuery = true)
    Page<AuditEventJpaEntity> findAllFiltered(
            @Param("severity") String severity,
            @Param("search")   String search,
            Pageable pageable);
}
