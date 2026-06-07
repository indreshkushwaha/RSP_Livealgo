package com.recurrentsolution.trading.application.dto;

import com.recurrentsolution.trading.domain.audit.AuditEvent;

import java.time.Instant;
import java.util.UUID;

/** View of a single AuditEvent for the run detail audit trail panel. */
public record AuditEventResponse(
        UUID    id,
        UUID    runId,
        String  eventType,
        String  severity,
        String  message,
        String  eventData,
        String  source,
        Instant occurredAt
) {
    public static AuditEventResponse from(AuditEvent e) {
        return new AuditEventResponse(
            e.id(), e.runId(), e.eventType(), e.severity(),
            e.message(), e.eventData(), e.source(), e.occurredAt()
        );
    }
}
