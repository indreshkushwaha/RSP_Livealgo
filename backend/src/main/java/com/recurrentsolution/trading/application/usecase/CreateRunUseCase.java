package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.CreateRunRequest;
import com.recurrentsolution.trading.application.dto.RunResponse;
import com.recurrentsolution.trading.application.port.AuditEventRepository;
import com.recurrentsolution.trading.application.port.RunRepository;
import com.recurrentsolution.trading.application.port.RunStateRepository;
import com.recurrentsolution.trading.application.service.StrategySnapshotService;
import com.recurrentsolution.trading.domain.audit.AuditEvent;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.strategy.StrategyNames;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import com.recurrentsolution.trading.domain.strategy.config.StrategyType;
import com.recurrentsolution.trading.runtime.event.RunCreatedEvent;
import com.recurrentsolution.trading.runtime.orchestrator.StrategyRegistry;
import com.recurrentsolution.trading.runtime.scheduler.RunSchedulerService;
import com.recurrentsolution.trading.shared.exception.InvalidRequestException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;

@Service
public class CreateRunUseCase {

    private static final String PHASE_SPREAD = StrategyNames.PHASE_SPREAD;

    private final RunRepository runRepository;
    private final RunStateRepository runStateRepository;
    private final AuditEventRepository auditEventRepository;
    private final StrategySnapshotService strategySnapshotService;
    private final RunSchedulerService runSchedulerService;
    private final StrategyRegistry strategyRegistry;
    private final ApplicationEventPublisher eventPublisher;

    public CreateRunUseCase(
            RunRepository runRepository,
            RunStateRepository runStateRepository,
            AuditEventRepository auditEventRepository,
            StrategySnapshotService strategySnapshotService,
            RunSchedulerService runSchedulerService,
            StrategyRegistry strategyRegistry,
            ApplicationEventPublisher eventPublisher) {
        this.runRepository = Objects.requireNonNull(runRepository);
        this.runStateRepository = Objects.requireNonNull(runStateRepository);
        this.auditEventRepository = Objects.requireNonNull(auditEventRepository);
        this.strategySnapshotService = Objects.requireNonNull(strategySnapshotService);
        this.runSchedulerService = Objects.requireNonNull(runSchedulerService);
        this.strategyRegistry = Objects.requireNonNull(strategyRegistry);
        this.eventPublisher = Objects.requireNonNull(eventPublisher);
    }

    @Transactional
    public RunResponse execute(CreateRunRequest request, String createdBy) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(createdBy, "createdBy must not be null");

        String strategyName = request.resolvedStrategyName();
        if (!strategyRegistry.exists(strategyName)) {
            throw new InvalidRequestException("strategyName", "unknown strategy: " + strategyName);
        }

        if (PHASE_SPREAD.equals(strategyName)) {
            return createScheduledPhaseSpreadRun(request, createdBy);
        }

        return createLegacyRun(request, createdBy, strategyName);
    }

    private RunResponse createScheduledPhaseSpreadRun(CreateRunRequest request, String createdBy) {
        UUID userId = UUID.fromString(createdBy);
        PhaseSpreadConfig configSnapshot = strategySnapshotService.createSnapshot(
                userId, StrategyType.PHASE_SPREAD);

        Run run = Run.createScheduled(
                PHASE_SPREAD,
                request.normalizedTargetInstrument(),
                request.validatedExpiryDate(),
                Money.of(request.validatedMaxLossLimit()),
                request.validatedLotSize(),
                request.validatedQuantityPerLot(),
                request.validatedMargin() != null ? Money.of(request.validatedMargin()) : null,
                UUID.randomUUID(),
                configSnapshot,
                createdBy
        );

        Run saved = runRepository.save(run);
        runStateRepository.saveAll(saved.drainPendingStateTransitions());
        auditEventRepository.save(AuditEvent.runCreated(saved.id(), saved.strategyName(), createdBy));

        runSchedulerService.registerScheduledTasks(saved, configSnapshot);

        eventPublisher.publishEvent(new RunCreatedEvent(saved.id()));
        return RunResponse.from(saved);
    }

    private RunResponse createLegacyRun(CreateRunRequest request, String createdBy, String strategyName) {
        Run run = Run.create(
                strategyName,
                request.normalizedTargetInstrument(),
                request.validatedExpiryDate(),
                Money.of(request.validatedMaxLossLimit()),
                request.validatedLotSize(),
                request.validatedQuantityPerLot(),
                request.validatedMargin() != null ? Money.of(request.validatedMargin()) : null,
                createdBy
        );

        Run saved = runRepository.save(run);
        runStateRepository.saveAll(saved.drainPendingStateTransitions());
        auditEventRepository.save(AuditEvent.runCreated(saved.id(), saved.strategyName(), createdBy));

        eventPublisher.publishEvent(new RunCreatedEvent(saved.id()));
        return RunResponse.from(saved);
    }
}
