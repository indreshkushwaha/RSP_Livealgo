package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.ForceCompleteRunRequest;
import com.recurrentsolution.trading.application.dto.RunResponse;
import com.recurrentsolution.trading.application.port.AuditEventRepository;
import com.recurrentsolution.trading.application.port.RunRepository;
import com.recurrentsolution.trading.domain.audit.AuditEvent;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.shared.exception.EntityNotFoundException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;

/**
 * ForceCompleteRunUseCase — administratively mark a run as COMPLETED.
 *
 * <p>Does not place broker exit orders. The RunOrchestrator handles runtime
 * cleanup (subscriptions, cache, scheduled tasks) on {@link ForceCompleteRequestedEvent}.</p>
 */
@Service
public class ForceCompleteRunUseCase {

    private final RunRepository runRepository;
    private final AuditEventRepository auditEventRepository;
    private final ApplicationEventPublisher eventPublisher;

    public ForceCompleteRunUseCase(
            RunRepository runRepository,
            AuditEventRepository auditEventRepository,
            ApplicationEventPublisher eventPublisher) {
        this.runRepository = Objects.requireNonNull(runRepository);
        this.auditEventRepository = Objects.requireNonNull(auditEventRepository);
        this.eventPublisher = Objects.requireNonNull(eventPublisher);
    }

    @Transactional
    public RunResponse execute(UUID runId, ForceCompleteRunRequest request) {
        Objects.requireNonNull(runId, "runId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        Run run = runRepository.findById(runId)
            .orElseThrow(() -> new EntityNotFoundException("Run", runId));

        if (run.status() == RunStatus.COMPLETED) {
            // Idempotent — safe to retry after a successful force-complete (e.g. double-click).
            return RunResponse.from(run);
        }

        auditEventRepository.save(
            AuditEvent.manualForceCompleteInitiated(runId, request.initiatedBy(), request.reason())
        );

        eventPublisher.publishEvent(
            new ForceCompleteRequestedEvent(runId, request.reason(), request.initiatedBy())
        );

        return RunResponse.from(run);
    }

    public record ForceCompleteRequestedEvent(UUID runId, String reason, String initiatedBy) {}
}
