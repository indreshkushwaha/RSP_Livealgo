package com.recurrentsolution.trading.runtime.scheduler;

import com.recurrentsolution.trading.application.port.ScheduledTaskRepository;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.scheduler.ScheduledTask;
import com.recurrentsolution.trading.domain.scheduler.TaskType;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("RunSchedulerService")
class RunSchedulerServiceTest {

    @Mock
    private ScheduledTaskRepository scheduledTaskRepository;

    @Test
    @DisplayName("registers ENTRY and EXIT tasks with correct trigger times")
    void registersTasksCorrectly() {
        RunSchedulerService service = new RunSchedulerService(scheduledTaskRepository);

        UUID runId = UUID.randomUUID();
        LocalDate expiryDate = LocalDate.now().plusWeeks(2);
        while (expiryDate.getDayOfWeek() != DayOfWeek.WEDNESDAY) {
            expiryDate = expiryDate.plusDays(1);
        }

        Run run = Run.reconstitute(
                runId, "PHASE_SPREAD", "SENSEX", expiryDate,
                Money.of(10000), 1, 20,
                com.recurrentsolution.trading.domain.run.RunStatus.SCHEDULED,
                Money.ZERO, Money.ZERO, Money.ZERO,
                null, null, null, null,
                null, null, 0,
                1L, java.time.Instant.now(), java.time.Instant.now(), "user",
                UUID.randomUUID(), null
        );

        PhaseSpreadConfig config = new PhaseSpreadConfig(
                50, 15, 300, 4,
                new BigDecimal("10000"),
                DayOfWeek.MONDAY,
                LocalTime.of(15, 0),
                DayOfWeek.WEDNESDAY,
                LocalTime.of(15, 15),
                List.of(76, 98, 115, 134),
                150
        );

        service.registerScheduledTasks(run, config);

        ArgumentCaptor<ScheduledTask> taskCaptor = ArgumentCaptor.forClass(ScheduledTask.class);
        verify(scheduledTaskRepository, times(2)).save(taskCaptor.capture());

        List<ScheduledTask> captured = taskCaptor.getAllValues();
        assertThat(captured).hasSize(2);

        ScheduledTask entryTask = captured.stream().filter(t -> t.taskType() == TaskType.ENTRY).findFirst().orElseThrow();
        ScheduledTask exitTask = captured.stream().filter(t -> t.taskType() == TaskType.EXIT).findFirst().orElseThrow();

        LocalDate monday = expiryDate.minusDays(2);
        assertThat(entryTask.triggerTime().toString()).isEqualTo(monday + "T15:00");
        assertThat(exitTask.triggerTime().toString()).isEqualTo(expiryDate + "T15:15");
    }
}
