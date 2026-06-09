package com.recurrentsolution.trading.runtime.scheduler;

import com.recurrentsolution.trading.application.port.ScheduledTaskRepository;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.scheduler.ScheduleTimeResolver;
import com.recurrentsolution.trading.domain.scheduler.ScheduledTask;
import com.recurrentsolution.trading.domain.scheduler.TaskType;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.util.Objects;

@Service
public class RunSchedulerService {

    private static final Logger log = LoggerFactory.getLogger(RunSchedulerService.class);

    private final ScheduledTaskRepository scheduledTaskRepository;

    public RunSchedulerService(ScheduledTaskRepository scheduledTaskRepository) {
        this.scheduledTaskRepository = Objects.requireNonNull(scheduledTaskRepository);
    }

    @Transactional
    public void registerScheduledTasks(Run run, PhaseSpreadConfig config) {
        Objects.requireNonNull(run, "run must not be null");
        Objects.requireNonNull(config, "config must not be null");

        ScheduleTimeResolver.ResolvedSchedule schedule = ScheduleTimeResolver.resolve(
                run.expiryDate(),
                config.entryDay(),
                config.entryTime(),
                config.exitDay(),
                config.exitTime()
        );

        ScheduleTimeResolver.requireEntryNotInPast(
                schedule.entryTrigger(),
                ZonedDateTime.now(ScheduleTimeResolver.IST)
        );

        LocalDateTime entryDateTime = schedule.entryTrigger().toLocalDateTime();
        LocalDateTime exitDateTime = schedule.exitTrigger().toLocalDateTime();

        ScheduledTask entryTask = ScheduledTask.create(
                run.id(), TaskType.ENTRY, entryDateTime, ScheduleTimeResolver.IST);
        ScheduledTask exitTask = ScheduledTask.create(
                run.id(), TaskType.EXIT, exitDateTime, ScheduleTimeResolver.IST);

        scheduledTaskRepository.save(entryTask);
        scheduledTaskRepository.save(exitTask);

        log.info("RunSchedulerService: registered ENTRY ({}) and EXIT ({}) tasks for runId={}",
                entryDateTime, exitDateTime, run.id());
    }
}
