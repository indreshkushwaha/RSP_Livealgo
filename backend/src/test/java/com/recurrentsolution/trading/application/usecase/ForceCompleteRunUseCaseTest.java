package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.ForceCompleteRunRequest;
import com.recurrentsolution.trading.application.dto.RunResponse;
import com.recurrentsolution.trading.application.port.AuditEventRepository;
import com.recurrentsolution.trading.application.port.RunRepository;
import com.recurrentsolution.trading.domain.audit.AuditEvent;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.shared.exception.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ForceCompleteRunUseCase")
class ForceCompleteRunUseCaseTest {

    @Mock private RunRepository runRepository;
    @Mock private AuditEventRepository auditEventRepository;
    @Mock private ApplicationEventPublisher eventPublisher;

    private ForceCompleteRunUseCase useCase;
    private UUID runId;

    @BeforeEach
    void setUp() {
        useCase = new ForceCompleteRunUseCase(runRepository, auditEventRepository, eventPublisher);
        runId = UUID.randomUUID();
    }

    @Test
    @DisplayName("publishes event for AWAITING_ENTRY run")
    void publishesEventForAwaitingEntry() {
        Run run = Run.create("PHASE_SPREAD", "SENSEX", LocalDate.now().plusDays(2),
                Money.of("5000"), 1, 20, "user@test.com");
        when(runRepository.findById(run.id())).thenReturn(Optional.of(run));

        ForceCompleteRunRequest request = new ForceCompleteRunRequest("user@test.com", "Stuck run cleanup");
        RunResponse response = useCase.execute(run.id(), request);

        assertThat(response.status()).isEqualTo(RunStatus.AWAITING_ENTRY);
        verify(auditEventRepository).save(any(AuditEvent.class));

        ArgumentCaptor<ForceCompleteRunUseCase.ForceCompleteRequestedEvent> captor =
                ArgumentCaptor.forClass(ForceCompleteRunUseCase.ForceCompleteRequestedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().runId()).isEqualTo(run.id());
        assertThat(captor.getValue().initiatedBy()).isEqualTo("user@test.com");
    }

    @Test
    @DisplayName("already COMPLETED run is idempotent — no duplicate event")
    void idempotentForCompletedRun() {
        Run run = Run.create("PHASE_SPREAD", "SENSEX", LocalDate.now().plusDays(2),
                Money.of("5000"), 1, 20, "user@test.com");
        run.forceComplete(java.time.Instant.now(), "user@test.com", "already done");
        when(runRepository.findById(run.id())).thenReturn(Optional.of(run));

        ForceCompleteRunRequest request = new ForceCompleteRunRequest("user@test.com", "retry");
        RunResponse response = useCase.execute(run.id(), request);

        assertThat(response.status()).isEqualTo(RunStatus.COMPLETED);
        verifyNoInteractions(eventPublisher);
        verifyNoInteractions(auditEventRepository);
    }

    @Test
    @DisplayName("throws when run not found")
    void throwsWhenNotFound() {
        when(runRepository.findById(runId)).thenReturn(Optional.empty());

        ForceCompleteRunRequest request = new ForceCompleteRunRequest("user@test.com", "cleanup");

        assertThatThrownBy(() -> useCase.execute(runId, request))
                .isInstanceOf(EntityNotFoundException.class);
    }
}
