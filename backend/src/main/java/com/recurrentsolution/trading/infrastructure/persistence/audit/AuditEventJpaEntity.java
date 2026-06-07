package com.recurrentsolution.trading.infrastructure.persistence.audit;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "audit_event")
@Getter @Setter @NoArgsConstructor
public class AuditEventJpaEntity {

    @Id
    private UUID id;

    @Column(name = "run_id")
    private UUID runId;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Column(name = "severity", nullable = false, length = 10)
    private String severity;

    @Column(name = "message", nullable = false, length = 500)
    private String message;

    @Column(name = "event_data", columnDefinition = "TEXT")
    private String eventData;

    @Column(name = "source", nullable = false, length = 200)
    private String source;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;
}
