package com.recurrentsolution.trading.runtime.event;

import com.recurrentsolution.trading.domain.scheduler.TaskType;
import java.time.Instant;
import java.util.UUID;

public record ScheduledTaskFiredEvent(
        UUID taskId,
        UUID runId,
        TaskType taskType,
        Instant firedAt
) {}
