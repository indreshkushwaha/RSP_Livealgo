package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.RecoverRunRequest;
import com.recurrentsolution.trading.application.dto.RecoverRunRequest.RecoveryAction;
import com.recurrentsolution.trading.application.dto.RunResponse;
import com.recurrentsolution.trading.application.port.AuditEventRepository;
import com.recurrentsolution.trading.application.port.RunRepository;
import com.recurrentsolution.trading.application.service.ReconciliationService;
import com.recurrentsolution.trading.domain.audit.AuditEvent;
import com.recurrentsolution.trading.domain.reconciliation.ReconciliationTrigger;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.shared.exception.EntityNotFoundException;
import com.recurrentsolution.trading.shared.exception.InvalidStateTransitionException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * User-initiated recovery while a run is in a failure state.
 */
@Service
public class RecoverRunUseCase {

    private static final Set<RunStatus> RECOVERABLE_STATUSES = Set.of(
            RunStatus.RECOVERY_PENDING,
            RunStatus.DEGRADED,
            RunStatus.MANUAL_INTERVENTION_REQUIRED);

    private final RunRepository runRepository;
    private final AuditEventRepository auditEventRepository;
    private final ReconciliationService reconciliationService;
    private final SquareOffRunUseCase squareOffRunUseCase;
    private final ForceCompleteRunUseCase forceCompleteRunUseCase;

    public RecoverRunUseCase(
            RunRepository runRepository,
            AuditEventRepository auditEventRepository,
            ReconciliationService reconciliationService,
            SquareOffRunUseCase squareOffRunUseCase,
            ForceCompleteRunUseCase forceCompleteRunUseCase) {
        this.runRepository = Objects.requireNonNull(runRepository);
        this.auditEventRepository = Objects.requireNonNull(auditEventRepository);
        this.reconciliationService = Objects.requireNonNull(reconciliationService);
        this.squareOffRunUseCase = Objects.requireNonNull(squareOffRunUseCase);
        this.forceCompleteRunUseCase = Objects.requireNonNull(forceCompleteRunUseCase);
    }

    @Transactional
    public RunResponse execute(UUID runId, RecoverRunRequest request) {
        Objects.requireNonNull(runId, "runId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        Run run = runRepository.findById(runId)
                .orElseThrow(() -> new EntityNotFoundException("Run", runId));

        if (request.action() != RecoveryAction.FORCE_COMPLETE
                && !RECOVERABLE_STATUSES.contains(run.status())) {
            throw new InvalidStateTransitionException(
                    "Cannot recover run " + runId + " in status " + run.status()
                    + " — run must be in a recovery state.");
        }

        auditEventRepository.save(AuditEvent.manualRecoveryInitiated(
                runId, request.action().name(), request.initiatedBy(), request.reason()));

        return switch (request.action()) {
            case SYNC_MISSING -> {
                reconciliationService.requestReconciliation(runId, ReconciliationTrigger.MANUAL_RECOVERY);
                yield RunResponse.from(run);
            }
            case SQUARE_OFF -> squareOffRunUseCase.execute(runId, new com.recurrentsolution.trading.application.dto.SquareOffRunRequest(
                    request.initiatedBy(), request.reason()));
            case FORCE_COMPLETE -> forceCompleteRunUseCase.execute(runId,
                    new com.recurrentsolution.trading.application.dto.ForceCompleteRunRequest(
                            request.initiatedBy(), request.reason()));
        };
    }
}
