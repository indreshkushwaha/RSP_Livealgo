package com.recurrentsolution.trading.application.port;

import com.recurrentsolution.trading.domain.audit.AuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * AuditEventRepository — port for appending to and querying the immutable audit log.
 *
 * <h2>Append-only design</h2>
 * The audit log is append-only. There is no {@code update} method and no {@code delete}
 * method on this port. If an audit event is wrong, a corrective event is appended —
 * the incorrect event remains for forensic purposes.
 *
 * <h2>Why not use a logging framework?</h2>
 * Log files are ephemeral and hard to query. The {@code audit_event} table is
 * queryable by run, event type, and time range, allowing the UI to display a
 * full audit trail for any run in a structured format.
 */
public interface AuditEventRepository {

    /**
     * Append a new audit event. The event is persisted immediately.
     *
     * <p>This method must NOT be called inside a broker-interacting transaction.
     * Audit events should be committed even if the outer business transaction rolls back.
     * In practice: use a separate {@code @Transactional(propagation = REQUIRES_NEW)}
     * on the adapter implementation.</p>
     */
    AuditEvent save(AuditEvent auditEvent);

    /**
     * Find all audit events for a given Run, ordered by event time ascending.
     * The ordering is critical — the audit trail must be a chronological sequence.
     */
    List<AuditEvent> findByRunIdOrderByOccurredAt(UUID runId);

    /**
     * Find the most recent audit event for a Run with the given event type.
     * Used to check what the last known action was for a run.
     */
    Optional<AuditEvent> findLatestByRunIdAndEventType(UUID runId, String eventType);

    /**
     * Global paginated query across all audit events — latest first.
     *
     * @param severity pass {@code null} to skip severity filter
     * @param search   pass {@code null} to skip full-text filter (matched on message/type/source)
     * @param pageable page + sort (caller should pass DESC by occurredAt)
     */
    Page<AuditEvent> findAllFiltered(String severity, String search, Pageable pageable);
}
