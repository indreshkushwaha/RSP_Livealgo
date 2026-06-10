package com.recurrentsolution.trading.infrastructure.persistence.audit;

import com.recurrentsolution.trading.application.port.AuditEventRepository;
import com.recurrentsolution.trading.domain.audit.AuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * AuditEventPersistenceAdapter — implements the append-only audit log port.
 *
 * <h2>Transaction propagation</h2>
 * {@link #save(AuditEvent)} joins the caller's transaction when one is active.
 * This is required when the audit row references an entity (e.g. {@code run_id})
 * created in the same transaction — a separate transaction cannot see uncommitted rows.
 *
 * {@link #saveSurvivingRollback(AuditEvent)} uses {@code REQUIRES_NEW} for events that
 * must persist even if the outer business transaction rolls back.
 */
@Repository
public class AuditEventPersistenceAdapter implements AuditEventRepository {

    private final AuditEventJpaRepository auditRepo;

    public AuditEventPersistenceAdapter(AuditEventJpaRepository auditRepo) {
        this.auditRepo = auditRepo;
    }

    @Override
    @Transactional
    public AuditEvent save(AuditEvent event) {
        return toDomain(auditRepo.save(toEntity(event)));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditEvent saveSurvivingRollback(AuditEvent event) {
        return toDomain(auditRepo.save(toEntity(event)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditEvent> findByRunIdOrderByOccurredAt(UUID runId) {
        return auditRepo.findByRunIdOrderByOccurredAtAsc(runId).stream().map(this::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AuditEvent> findLatestByRunIdAndEventType(UUID runId, String eventType) {
        return auditRepo.findTopByRunIdAndEventTypeOrderByOccurredAtDesc(runId, eventType)
                        .map(this::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AuditEvent> findAllFiltered(String severity, String search, Pageable pageable) {
        return auditRepo.findAllFiltered(severity, search, pageable).map(this::toDomain);
    }

    // ── Mapping ──────────────────────────────────────────────────────────

    private AuditEventJpaEntity toEntity(AuditEvent a) {
        AuditEventJpaEntity e = new AuditEventJpaEntity();
        e.setId(a.id());
        e.setRunId(a.runId());
        e.setEventType(a.eventType());
        e.setSeverity(a.severity());
        e.setMessage(a.message());
        e.setEventData(a.eventData());
        e.setSource(a.source());
        e.setOccurredAt(a.occurredAt());
        return e;
    }

    private AuditEvent toDomain(AuditEventJpaEntity e) {
        return new AuditEvent(
            e.getId(), e.getRunId(), e.getEventType(), e.getSeverity(),
            e.getMessage(), e.getEventData(), e.getSource(), e.getOccurredAt()
        );
    }
}
