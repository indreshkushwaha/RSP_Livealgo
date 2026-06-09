package com.recurrentsolution.trading.domain.scheduler;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;
import java.util.UUID;

public class ScheduledTask {
    private final UUID id;
    private final UUID runId;
    private final TaskType taskType;
    private final LocalDateTime triggerTime;
    private final ZoneId timezone;
    private TaskStatus status;
    private final Instant createdAt;
    private Instant firedAt;

    public ScheduledTask(
            UUID id,
            UUID runId,
            TaskType taskType,
            LocalDateTime triggerTime,
            ZoneId timezone,
            TaskStatus status,
            Instant createdAt,
            Instant firedAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.runId = Objects.requireNonNull(runId, "runId must not be null");
        this.taskType = Objects.requireNonNull(taskType, "taskType must not be null");
        this.triggerTime = Objects.requireNonNull(triggerTime, "triggerTime must not be null");
        this.timezone = Objects.requireNonNull(timezone, "timezone must not be null");
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.firedAt = firedAt;
    }

    public static ScheduledTask create(UUID runId, TaskType taskType, LocalDateTime triggerTime, ZoneId timezone) {
        return new ScheduledTask(
                UUID.randomUUID(),
                runId,
                taskType,
                triggerTime,
                timezone,
                TaskStatus.PENDING,
                Instant.now(),
                null
        );
    }

    public static ScheduledTask reconstitute(
            UUID id,
            UUID runId,
            TaskType taskType,
            LocalDateTime triggerTime,
            ZoneId timezone,
            TaskStatus status,
            Instant createdAt,
            Instant firedAt) {
        return new ScheduledTask(
                id,
                runId,
                taskType,
                triggerTime,
                timezone,
                status,
                createdAt != null ? createdAt : Instant.now(),
                firedAt
        );
    }

    public UUID id() {
        return id;
    }

    public UUID runId() {
        return runId;
    }

    public TaskType taskType() {
        return taskType;
    }

    public LocalDateTime triggerTime() {
        return triggerTime;
    }

    public ZoneId timezone() {
        return timezone;
    }

    public TaskStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant firedAt() {
        return firedAt;
    }

    public void markFired(Instant firedAt) {
        this.status = TaskStatus.FIRED;
        this.firedAt = Objects.requireNonNull(firedAt, "firedAt must not be null");
    }

    public void cancel() {
        this.status = TaskStatus.CANCELLED;
    }
}
