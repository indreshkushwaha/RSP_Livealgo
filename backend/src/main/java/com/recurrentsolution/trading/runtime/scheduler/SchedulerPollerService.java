package com.recurrentsolution.trading.runtime.scheduler;

import com.recurrentsolution.trading.application.port.ScheduledTaskRepository;
import com.recurrentsolution.trading.domain.scheduler.ScheduledTask;
import com.recurrentsolution.trading.runtime.event.ScheduledTaskFiredEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class SchedulerPollerService {

    private static final Logger log = LoggerFactory.getLogger(SchedulerPollerService.class);

    private final ScheduledTaskRepository scheduledTaskRepository;
    private final ApplicationEventPublisher eventPublisher;

    public SchedulerPollerService(
            ScheduledTaskRepository scheduledTaskRepository,
            ApplicationEventPublisher eventPublisher) {
        this.scheduledTaskRepository = scheduledTaskRepository;
        this.eventPublisher = eventPublisher;
    }

    @Scheduled(fixedDelay = 30000) // Poll every 30 seconds
    @Transactional
    public void pollTasks() {
        Instant now = Instant.now();
        List<ScheduledTask> pending = scheduledTaskRepository.findPendingBefore(now);
        if (pending.isEmpty()) {
            return;
        }

        log.info("SchedulerPollerService: found {} pending task(s) to fire", pending.size());
        for (ScheduledTask task : pending) {
            try {
                scheduledTaskRepository.markFired(task.id(), now);
                eventPublisher.publishEvent(new ScheduledTaskFiredEvent(
                        task.id(),
                        task.runId(),
                        task.taskType(),
                        now
                ));
                log.info("SchedulerPollerService: fired task id={} runId={} type={}",
                        task.id(), task.runId(), task.taskType());
            } catch (Exception e) {
                log.error("SchedulerPollerService: failed to fire task id={} runId={}",
                        task.id(), task.runId(), e);
            }
        }
    }
}
