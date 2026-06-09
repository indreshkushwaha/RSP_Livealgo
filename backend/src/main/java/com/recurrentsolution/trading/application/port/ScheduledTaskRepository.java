package com.recurrentsolution.trading.application.port;

import com.recurrentsolution.trading.domain.scheduler.ScheduledTask;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ScheduledTaskRepository {
    ScheduledTask save(ScheduledTask task);
    Optional<ScheduledTask> findById(UUID id);
    List<ScheduledTask> findPendingByRunId(UUID runId);
    List<ScheduledTask> findPendingBefore(Instant cutoff);
    void markFired(UUID taskId, Instant firedAt);
    void cancelByRunId(UUID runId);
}
