package com.recurrentsolution.trading.infrastructure.persistence.run;

import com.recurrentsolution.trading.application.port.RunRepository;
import com.recurrentsolution.trading.application.port.RunStateRepository;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunState;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.infrastructure.persistence.converter.PhaseSpreadConfigConverter;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * RunPersistenceAdapter — implements both {@link RunRepository} and {@link RunStateRepository}.
 *
 * <p>Combining them in one adapter is intentional: run and run_state writes always
 * happen together (same transaction). One adapter = one join point for debugging.</p>
 *
 * <h2>Mapping strategy</h2>
 * Domain → JPA: {@code toEntity(Run)} copies all fields to a new {@link RunJpaEntity}.
 * JPA → Domain: {@code toDomain(RunJpaEntity)} calls {@link Run#reconstitute}.
 * No MapStruct — the mapping is explicit and compiler-verified.
 */
@Repository
public class RunPersistenceAdapter implements RunRepository, RunStateRepository {

    private final RunJpaRepository      runRepo;
    private final RunStateJpaRepository stateRepo;

    public RunPersistenceAdapter(RunJpaRepository runRepo, RunStateJpaRepository stateRepo) {
        this.runRepo   = runRepo;
        this.stateRepo = stateRepo;
    }

    // ── RunRepository ────────────────────────────────────────────────────

    @Override
    @Transactional
    public Run save(Run run) {
        RunJpaEntity entity = toEntity(run);
        RunJpaEntity saved  = runRepo.save(entity);
        return toDomain(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Run> findById(UUID id) {
        return runRepo.findById(id).map(this::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Run> findAllOrderedByCreatedAtDesc() {
        return runRepo.findAllByOrderByCreatedAtDesc().stream().map(this::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Run> findByStatusIn(List<RunStatus> statuses) {
        List<String> statusStrings = statuses.stream().map(Enum::name).toList();
        return runRepo.findByStatusIn(statusStrings).stream().map(this::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByStatus(RunStatus status) {
        return runRepo.existsByStatus(status.name());
    }

    // ── RunStateRepository ───────────────────────────────────────────────

    @Override
    @Transactional
    public RunState save(RunState runState) {
        return toDomain(stateRepo.save(toEntity(runState)));
    }

    @Override
    @Transactional
    public List<RunState> saveAll(List<RunState> runStates) {
        List<RunStateJpaEntity> entities = runStates.stream().map(this::toEntity).toList();
        return stateRepo.saveAll(entities).stream().map(this::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<RunState> findByRunIdOrderByTransitionedAt(UUID runId) {
        return stateRepo.findByRunIdOrderByTransitionedAtAsc(runId).stream().map(this::toDomain).toList();
    }

    // ── Domain ↔ JPA mapping ─────────────────────────────────────────────

    private RunJpaEntity toEntity(Run r) {
        RunJpaEntity e = new RunJpaEntity();
        e.setId(r.id());
        e.setStrategyName(r.strategyName());
        e.setTargetInstrument(r.targetInstrument());
        e.setExpiryDate(r.expiryDate());
        e.setStatus(r.status().name());
        e.setMaxLossLimit(r.maxLossLimit());
        e.setLotSize(r.lotSize());
        e.setQuantityPerLot(r.quantityPerLot());
        e.setMargin(r.margin());
        e.setRealisedPnl(r.realisedPnl());
        e.setUnrealisedPnl(r.unrealisedPnl());
        e.setTotalCharges(r.totalCharges());
        e.setEntryAt(r.entryAt());
        e.setExitAt(r.exitAt());
        e.setEntrySpotPrice(r.entrySpotPrice());
        e.setExitSpotPrice(r.exitSpotPrice());
        e.setBrokerSessionId(r.brokerSessionId());
        e.setFailureReason(r.failureReason());
        e.setRecoveryAttempts(r.recoveryAttempts());
        e.setVersion(r.version());
        e.setCreatedAt(r.createdAt());
        e.setUpdatedAt(r.updatedAt());
        e.setCreatedBy(r.createdBy());
        e.setConfigSnapshotId(r.configSnapshotId());
        e.setConfigSnapshot(PhaseSpreadConfigConverter.toJson(r.configSnapshot()));
        return e;
    }

    private Run toDomain(RunJpaEntity e) {
        return Run.reconstitute(
            e.getId(), e.getStrategyName(), e.getTargetInstrument(), e.getExpiryDate(),
            e.getMaxLossLimit(), e.getLotSize(), e.getQuantityPerLot(), e.getMargin(),
            RunStatus.valueOf(e.getStatus()),
            e.getRealisedPnl()   != null ? e.getRealisedPnl()   : Money.ZERO,
            e.getUnrealisedPnl() != null ? e.getUnrealisedPnl() : Money.ZERO,
            e.getTotalCharges()  != null ? e.getTotalCharges()  : Money.ZERO,
            e.getEntryAt(), e.getExitAt(), e.getEntrySpotPrice(), e.getExitSpotPrice(),
            e.getBrokerSessionId(), e.getFailureReason(), e.getRecoveryAttempts(),
            e.getVersion(), e.getCreatedAt(), e.getUpdatedAt(), e.getCreatedBy(),
            e.getConfigSnapshotId(), PhaseSpreadConfigConverter.fromJson(e.getConfigSnapshot())
        );
    }

    private RunStateJpaEntity toEntity(RunState s) {
        RunStateJpaEntity e = new RunStateJpaEntity();
        e.setId(s.id());
        e.setRunId(s.runId());
        e.setFromStatus(s.fromStatus() != null ? s.fromStatus().name() : null);
        e.setToStatus(s.toStatus().name());
        e.setTransitionedAt(s.transitionedAt());
        e.setTriggerSource(s.triggerSource());
        e.setContextNote(s.contextNote());
        e.setPnlAtTransition(s.pnlAtTransition());
        return e;
    }

    private RunState toDomain(RunStateJpaEntity e) {
        return new RunState(
            e.getId(), e.getRunId(),
            e.getFromStatus() != null ? RunStatus.valueOf(e.getFromStatus()) : null,
            RunStatus.valueOf(e.getToStatus()),
            e.getTriggerSource(), e.getContextNote(),
            e.getPnlAtTransition(),
            e.getTransitionedAt()
        );
    }
}
