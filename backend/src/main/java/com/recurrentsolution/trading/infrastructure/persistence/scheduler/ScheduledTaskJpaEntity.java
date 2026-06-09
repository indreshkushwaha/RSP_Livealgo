package com.recurrentsolution.trading.infrastructure.persistence.scheduler;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "scheduled_task")
@Getter @Setter @NoArgsConstructor
public class ScheduledTaskJpaEntity {

    @Id
    private UUID id;

    @Column(name = "run_id", nullable = false)
    private UUID runId;

    @Column(name = "task_type", nullable = false, length = 20)
    private String taskType;

    @Column(name = "trigger_time", nullable = false)
    private Instant triggerTime;

    @Column(name = "timezone", nullable = false, length = 50)
    private String timezone;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "fired_at")
    private Instant firedAt;
}
