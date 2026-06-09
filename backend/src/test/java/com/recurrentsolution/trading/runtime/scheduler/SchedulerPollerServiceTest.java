package com.recurrentsolution.trading.runtime.scheduler;

import com.recurrentsolution.trading.application.port.ScheduledTaskRepository;
import com.recurrentsolution.trading.domain.scheduler.ScheduledTask;
import com.recurrentsolution.trading.domain.scheduler.TaskType;
import com.recurrentsolution.trading.runtime.event.ScheduledTaskFiredEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("SchedulerPollerService")
class SchedulerPollerServiceTest {

    @Mock
    private ScheduledTaskRepository scheduledTaskRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Test
    @DisplayName("polls pending tasks and fires event")
    void pollsAndFiresEvents() {
        SchedulerPollerService poller = new SchedulerPollerService(scheduledTaskRepository, eventPublisher);

        UUID runId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        ScheduledTask task = ScheduledTask.reconstitute(
                taskId, runId, TaskType.ENTRY,
                LocalDateTime.now().minusMinutes(5),
                ZoneId.of("Asia/Kolkata"),
                com.recurrentsolution.trading.domain.scheduler.TaskStatus.PENDING,
                Instant.now(),
                null
        );

        when(scheduledTaskRepository.findPendingBefore(any(Instant.class))).thenReturn(List.of(task));

        poller.pollTasks();

        verify(scheduledTaskRepository).markFired(eq(taskId), any(Instant.class));
        verify(eventPublisher).publishEvent(any(ScheduledTaskFiredEvent.class));
    }
}
