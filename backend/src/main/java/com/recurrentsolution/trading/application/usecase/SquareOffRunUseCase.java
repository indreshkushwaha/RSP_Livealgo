package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.RunResponse;
import com.recurrentsolution.trading.application.dto.SquareOffRunRequest;
import com.recurrentsolution.trading.application.port.AuditEventRepository;
import com.recurrentsolution.trading.application.port.RunRepository;
import com.recurrentsolution.trading.domain.audit.AuditEvent;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.shared.exception.EntityNotFoundException;
import com.recurrentsolution.trading.shared.exception.InvalidStateTransitionException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * SquareOffRunUseCase — manually trigger a square-off for an active run.
 *
 * <h2>What this use case does NOT do</h2>
 * It does NOT place broker orders. The actual order placement is the
 * RunOrchestrator's responsibility. This use case:
 * <ol>
 *   <li>Validates the run is in a squarable state (ACTIVE)</li>
 *   <li>Records the manual square-off intent in the audit log</li>
 *   <li>Publishes a {@link SquareOffRequestedEvent} for the RunOrchestrator</li>
 * </ol>
 * The RunOrchestrator, on receiving the event, places exit orders via the broker.
 *
 * <h2>Why publish an event instead of calling the orchestrator directly?</h2>
 * The RunOrchestrator manages live state in memory (tick subscriptions, order tracking).
 * A REST call from a use case would violate the layer hierarchy:
 * application → runtime is an upward dependency, which is forbidden.
 * Spring's {@link ApplicationEventPublisher} provides a decoupled channel that
 * the runtime layer can subscribe to without the application layer knowing about it.
 *
 * <h2>Squarable states</h2>
 * ACTIVE is the only squarable state via this use case.
 * AWAITING_ENTRY: cancel the run instead (a different use case).
 * RECOVERY_PENDING and DEGRADED are allowed when the user chooses square-off from recovery UI.
 */
@Service
public class SquareOffRunUseCase {

    /** Statuses from which a manual square-off is a valid operation. */
    private static final Set<RunStatus> SQUARABLE_STATUSES = Set.of(
            RunStatus.ACTIVE,
            RunStatus.RECOVERY_PENDING,
            RunStatus.DEGRADED);

    private final RunRepository          runRepository;
    private final AuditEventRepository   auditEventRepository;
    private final ApplicationEventPublisher eventPublisher;

    public SquareOffRunUseCase(
            RunRepository runRepository,
            AuditEventRepository auditEventRepository,
            ApplicationEventPublisher eventPublisher) {
        this.runRepository       = Objects.requireNonNull(runRepository);
        this.auditEventRepository = Objects.requireNonNull(auditEventRepository);
        this.eventPublisher      = Objects.requireNonNull(eventPublisher);
    }

    @Transactional
    public RunResponse execute(UUID runId, SquareOffRunRequest request) {
        Objects.requireNonNull(runId,   "runId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        Run run = runRepository.findById(runId)
            .orElseThrow(() -> new EntityNotFoundException("Run", runId));

        if (!SQUARABLE_STATUSES.contains(run.status())) {
            throw new InvalidStateTransitionException(
                "Cannot square off Run " + runId + " in status " + run.status()
                + ". Run must be ACTIVE to initiate a manual square-off."
            );
        }

        auditEventRepository.save(
            AuditEvent.manualSquareOffInitiated(runId, request.initiatedBy())
        );

        // Publish the event AFTER the audit is persisted but within the same transaction.
        // Spring fires ApplicationEvent listeners after commit by default when
        // @TransactionalEventListener is used in the runtime layer.
        eventPublisher.publishEvent(new SquareOffRequestedEvent(runId, request.reason(), request.initiatedBy()));

        return RunResponse.from(run);
    }

    /**
     * Internal domain event published when a manual square-off is requested.
     * The RunOrchestrator in the {@code runtime} layer listens for this event.
     *
     * <p>Using a dedicated event type (not a generic string) ensures that the
     * compiler validates all event listeners when the event fields change.</p>
     */
    public record SquareOffRequestedEvent(UUID runId, String reason, String initiatedBy) {}
}
