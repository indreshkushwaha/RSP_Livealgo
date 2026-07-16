package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.CreateRunRequest;
import com.recurrentsolution.trading.application.dto.RunResponse;
import com.recurrentsolution.trading.application.port.AuditEventRepository;
import com.recurrentsolution.trading.application.port.RunRepository;
import com.recurrentsolution.trading.application.port.RunStateRepository;
import com.recurrentsolution.trading.application.service.StrategySnapshotService;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfigDefaults;
import com.recurrentsolution.trading.domain.strategy.config.StrategyType;
import com.recurrentsolution.trading.runtime.orchestrator.StrategyRegistry;
import com.recurrentsolution.trading.runtime.event.RunCreatedEvent;
import com.recurrentsolution.trading.runtime.scheduler.RunSchedulerService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.context.ApplicationEventPublisher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("CreateRunUseCase")
class CreateRunUseCaseTest {

    @Mock
    private RunRepository runRepository;
    @Mock
    private RunStateRepository runStateRepository;
    @Mock
    private AuditEventRepository auditEventRepository;
    @Mock
    private StrategySnapshotService strategySnapshotService;
    @Mock
    private RunSchedulerService runSchedulerService;
    @Mock
    private StrategyRegistry strategyRegistry;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private CreateRunUseCase useCase;

    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        useCase = new CreateRunUseCase(
                runRepository,
                runStateRepository,
                auditEventRepository,
                strategySnapshotService,
                runSchedulerService,
                strategyRegistry,
                eventPublisher
        );
    }

    @Test
    @DisplayName("creates legacy run in AWAITING_ENTRY status")
    void createsLegacyRun() {
        when(strategyRegistry.exists("ShortStraddle")).thenReturn(true);
        when(runRepository.save(any(Run.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateRunRequest request = new CreateRunRequest(
                null,
                "ShortStraddle",
                "NIFTY",
                LocalDate.now().plusDays(2),
                new BigDecimal("5000"),
                1,
                50,
                null
        );

        RunResponse response = useCase.execute(request, userId.toString());

        assertThat(response.strategyName()).isEqualTo("ShortStraddle");
        assertThat(response.status()).isEqualTo(RunStatus.AWAITING_ENTRY);

        verify(runRepository).save(any(Run.class));
        verifyNoInteractions(runSchedulerService);
    }

    @Test
    @DisplayName("creates scheduled PHASE_SPREAD run from frontend payload and registers tasks")
    void createsScheduledRun() {
        LocalDate expiryDate = LocalDate.now().plusDays(3);

        when(strategyRegistry.exists("PHASE_SPREAD")).thenReturn(true);
        when(strategySnapshotService.createSnapshot(userId, StrategyType.PHASE_SPREAD))
                .thenReturn(PhaseSpreadConfigDefaults.platformDefault());
        when(runRepository.save(any(Run.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateRunRequest request = new CreateRunRequest(
                null,
                "PhasedSpread",
                "SENSEX",
                expiryDate,
                new BigDecimal("10000"),
                1,
                20,
                null
        );

        RunResponse response = useCase.execute(request, userId.toString());

        assertThat(response.strategyName()).isEqualTo("PHASE_SPREAD");
        assertThat(response.status()).isEqualTo(RunStatus.SCHEDULED);
        assertThat(response.targetInstrument()).isEqualTo("SENSEX");
        assertThat(response.expiryDate()).isEqualTo(expiryDate);

        verify(runRepository).save(any(Run.class));
        verify(runSchedulerService).registerScheduledTasks(any(Run.class), eq(PhaseSpreadConfigDefaults.platformDefault()));
    }
}
