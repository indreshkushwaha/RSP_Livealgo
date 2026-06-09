package com.recurrentsolution.trading.infrastructure.persistence.scheduler;

import com.recurrentsolution.trading.application.port.ScheduledTaskRepository;
import com.recurrentsolution.trading.domain.scheduler.ScheduledTask;
import com.recurrentsolution.trading.domain.scheduler.TaskStatus;
import com.recurrentsolution.trading.domain.scheduler.TaskType;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class ScheduledTaskPersistenceAdapter implements ScheduledTaskRepository {

    private final ScheduledTaskJpaRepository jpaRepo;

    public ScheduledTaskPersistenceAdapter(ScheduledTaskJpaRepository jpaRepo) {
        this.jpaRepo = jpaRepo;
    }

    @Override
    @Transactional
    public ScheduledTask save(ScheduledTask task) {
        ScheduledTaskJpaEntity entity = toEntity(task);
        ScheduledTaskJpaEntity saved = jpaRepo.save(entity);
        return toDomain(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ScheduledTask> findById(UUID id) {
        return jpaRepo.findById(id).map(this::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ScheduledTask> findPendingByRunId(UUID runId) {
        return jpaRepo.findByRunIdAndStatus(runId, TaskStatus.PENDING.name()).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ScheduledTask> findPendingBefore(Instant cutoff) {
        return jpaRepo.findByStatusAndTriggerTimeLessThanEqual(TaskStatus.PENDING.name(), cutoff).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public void markFired(UUID taskId, Instant firedAt) {
        jpaRepo.updateStatusAndFiredAt(taskId, TaskStatus.FIRED.name(), firedAt);
    }

    @Override
    @Transactional
    public void cancelByRunId(UUID runId) {
        jpaRepo.cancelPendingByRunId(runId);
    }

    private ScheduledTaskJpaEntity toEntity(ScheduledTask task) {
        ScheduledTaskJpaEntity entity = new ScheduledTaskJpaEntity();
        entity.setId(task.id());
        entity.setRunId(task.runId());
        entity.setTaskType(task.taskType().name());
        entity.setTriggerTime(task.triggerTime().atZone(task.timezone()).toInstant());
        entity.setTimezone(task.timezone().getId());
        entity.setStatus(task.status().name());
        entity.setCreatedAt(task.createdAt());
        entity.setFiredAt(task.firedAt());
        return entity;
    }

    private ScheduledTask toDomain(ScheduledTaskJpaEntity entity) {
        ZoneId tz = ZoneId.of(entity.getTimezone());
        LocalDateTime triggerTime = LocalDateTime.ofInstant(entity.getTriggerTime(), tz);
        return new ScheduledTask(
                entity.getId(),
                entity.getRunId(),
                TaskType.valueOf(entity.getTaskType()),
                triggerTime,
                tz,
                TaskStatus.valueOf(entity.getStatus()),
                entity.getCreatedAt(),
                entity.getFiredAt()
        );
    }
}
