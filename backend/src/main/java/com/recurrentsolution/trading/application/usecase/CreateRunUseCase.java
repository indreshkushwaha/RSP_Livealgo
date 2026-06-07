package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.CreateRunRequest;
import com.recurrentsolution.trading.application.dto.RunResponse;
import com.recurrentsolution.trading.application.port.AuditEventRepository;
import com.recurrentsolution.trading.application.port.RunRepository;
import com.recurrentsolution.trading.application.port.RunStateRepository;
import com.recurrentsolution.trading.domain.audit.AuditEvent;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.run.Run;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * CreateRunUseCase — create a new trading run in AWAITING_ENTRY state.
 *
 * <h2>What this use case does</h2>
 * <ol>
 *   <li>Validates the request (DTO compact constructor already checks nulls/range)</li>
 *   <li>Creates a {@link Run} domain object via {@code Run.create()}</li>
 *   <li>Persists the Run — triggers the initial RunState record via {@code drainPendingStateTransitions()}</li>
 *   <li>Persists the initial AuditEvent</li>
 *   <li>Returns a {@link RunResponse} DTO — no domain objects cross the layer boundary</li>
 * </ol>
 *
 * <h2>No broker call here</h2>
 * Creating a Run is a pure database operation. No broker session is required
 * at this stage — the RunOrchestrator will check for an active session when
 * it processes the first tick for this run.
 *
 * <h2>@Transactional scope</h2>
 * The entire method runs in one transaction: Run + RunState + AuditEvent are
 * committed atomically. If the audit event save fails, the run is not created.
 */
@Service
public class CreateRunUseCase {

    private final RunRepository       runRepository;
    private final RunStateRepository  runStateRepository;
    private final AuditEventRepository auditEventRepository;

    public CreateRunUseCase(
            RunRepository runRepository,
            RunStateRepository runStateRepository,
            AuditEventRepository auditEventRepository) {
        this.runRepository        = Objects.requireNonNull(runRepository);
        this.runStateRepository   = Objects.requireNonNull(runStateRepository);
        this.auditEventRepository = Objects.requireNonNull(auditEventRepository);
    }

    @Transactional
    public RunResponse execute(CreateRunRequest request, String createdBy) {
        Objects.requireNonNull(request,   "request must not be null");
        Objects.requireNonNull(createdBy, "createdBy must not be null");

        Run run = Run.create(
            request.strategyName(),
            request.targetInstrument(),
            request.expiryDate(),
            Money.of(request.maxLossLimit()),
            request.lotSize(),
            request.quantityPerLot(),
            createdBy
        );

        Run saved = runRepository.save(run);

        // Drain the pending RunState records created inside Run.create() and persist them
        runStateRepository.saveAll(saved.drainPendingStateTransitions());

        auditEventRepository.save(AuditEvent.runCreated(saved.id(), saved.strategyName(), createdBy));

        return RunResponse.from(saved);
    }
}
