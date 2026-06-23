package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.AuditEventResponse;
import com.recurrentsolution.trading.application.dto.BrokerOrderResponse;
import com.recurrentsolution.trading.application.dto.LegResponse;
import com.recurrentsolution.trading.application.dto.OptionPairResponse;
import com.recurrentsolution.trading.application.dto.ReconciliationStatusResponse;
import com.recurrentsolution.trading.application.dto.RunResponse;
import com.recurrentsolution.trading.domain.reconciliation.ReconciliationResult;
import com.recurrentsolution.trading.runtime.reconciliation.RunReconciliationCache;
import com.recurrentsolution.trading.application.port.AuditEventRepository;
import com.recurrentsolution.trading.application.port.BrokerOrderRepository;
import com.recurrentsolution.trading.application.port.LegRepository;
import com.recurrentsolution.trading.application.port.OptionPairRepository;
import com.recurrentsolution.trading.application.port.RunRepository;
import com.recurrentsolution.trading.shared.exception.EntityNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * RunQueryService — read-only queries for the REST layer.
 *
 * <h2>Why a separate query service instead of putting reads in use cases?</h2>
 * Command use cases ({@code CreateRunUseCase}, etc.) have @Transactional with
 * read-write propagation. Read queries are better isolated:
 * <ul>
 *   <li>{@code @Transactional(readOnly = true)} hints to the JPA provider to skip
 *       dirty checking and flush before queries — reduces overhead on read paths.</li>
 *   <li>Clear separation of Commands (mutating) vs Queries (read-only) follows
 *       the CQRS principle at the application layer level.</li>
 * </ul>
 *
 * <h2>No broker calls here</h2>
 * All methods in this service are pure database reads.
 */
@Service
@Transactional(readOnly = true)
public class RunQueryService {

    private final RunRepository          runRepository;
    private final LegRepository          legRepository;
    private final OptionPairRepository   optionPairRepository;
    private final BrokerOrderRepository  brokerOrderRepository;
    private final AuditEventRepository   auditEventRepository;
    private final RunReconciliationCache reconciliationCache;

    public RunQueryService(
            RunRepository runRepository,
            LegRepository legRepository,
            OptionPairRepository optionPairRepository,
            BrokerOrderRepository brokerOrderRepository,
            AuditEventRepository auditEventRepository,
            RunReconciliationCache reconciliationCache) {
        this.runRepository        = Objects.requireNonNull(runRepository);
        this.legRepository        = Objects.requireNonNull(legRepository);
        this.optionPairRepository = Objects.requireNonNull(optionPairRepository);
        this.brokerOrderRepository = Objects.requireNonNull(brokerOrderRepository);
        this.auditEventRepository = Objects.requireNonNull(auditEventRepository);
        this.reconciliationCache  = Objects.requireNonNull(reconciliationCache);
    }

    /**
     * Return all runs ordered by creation time descending (most recent first).
     * Used by the {@code GET /v1/runs} endpoint.
     */
    public List<RunResponse> findAllRuns() {
        return runRepository.findAllOrderedByCreatedAtDesc()
            .stream()
            .map(RunResponse::from)
            .toList();
    }

    /**
     * Return a single run by ID.
     * Used by the {@code GET /v1/runs/{id}} endpoint.
     *
     * @throws EntityNotFoundException if the run does not exist
     */
    public RunResponse findRunById(UUID runId) {
        return runRepository.findById(runId)
            .map(RunResponse::from)
            .orElseThrow(() -> new EntityNotFoundException("Run", runId));
    }

    /**
     * Return all legs for a run, ordered by leg number.
     * Used by the {@code GET /v1/runs/{id}/legs} endpoint.
     *
     * @throws EntityNotFoundException if the run does not exist
     */
    public List<LegResponse> findLegsByRunId(UUID runId) {
        // Verify run exists before querying legs — better error message
        if (runRepository.findById(runId).isEmpty()) {
            throw new EntityNotFoundException("Run", runId);
        }
        return legRepository.findByRunIdOrderByLegNumber(runId)
            .stream()
            .map(LegResponse::from)
            .toList();
    }

    /**
     * Return the phase-spread option pairs (CE/PE) for a run, with phase and status.
     * Used by the {@code GET /v1/runs/{id}/pairs} endpoint. Empty for legacy strategies.
     *
     * @throws EntityNotFoundException if the run does not exist
     */
    public List<OptionPairResponse> findPairsByRunId(UUID runId) {
        if (runRepository.findById(runId).isEmpty()) {
            throw new EntityNotFoundException("Run", runId);
        }
        return optionPairRepository.findByRunId(runId)
            .stream()
            .map(OptionPairResponse::from)
            .toList();
    }

    /**
     * Return all broker orders for a run, ordered by creation time.
     * Used by the {@code GET /v1/runs/{id}/orders} endpoint.
     *
     * @throws EntityNotFoundException if the run does not exist
     */
    /**
     * Last cached reconciliation compare result for a run.
     * Returns MATCHED with no mismatches if reconciliation has not run yet.
     */
    public ReconciliationStatusResponse findReconciliationStatus(UUID runId) {
        if (runRepository.findById(runId).isEmpty()) {
            throw new EntityNotFoundException("Run", runId);
        }
        return reconciliationCache.get(runId)
                .map(ReconciliationStatusResponse::from)
                .orElseGet(() -> ReconciliationStatusResponse.from(
                        ReconciliationResult.matched(Instant.now())));
    }

    public List<BrokerOrderResponse> findOrdersByRunId(UUID runId) {
        if (runRepository.findById(runId).isEmpty()) {
            throw new EntityNotFoundException("Run", runId);
        }
        return brokerOrderRepository.findByRunIdOrderByCreatedAt(runId)
            .stream()
            .map(BrokerOrderResponse::from)
            .toList();
    }

    /**
     * Return the full audit trail for a run, ordered by event time.
     * Used by the {@code GET /v1/runs/{id}/audit} endpoint.
     *
     * @throws EntityNotFoundException if the run does not exist
     */
    public List<AuditEventResponse> findAuditEventsByRunId(UUID runId) {
        if (runRepository.findById(runId).isEmpty()) {
            throw new EntityNotFoundException("Run", runId);
        }
        return auditEventRepository.findByRunIdOrderByOccurredAt(runId)
            .stream()
            .map(AuditEventResponse::from)
            .toList();
    }

    /**
     * Return all audit events across all runs — paginated, latest first.
     * Supports optional {@code severity} and free-text {@code search} filters.
     * Used by the {@code GET /v1/audit} admin logs endpoint.
     *
     * @param page     0-based page index
     * @param size     page size (capped to 200 to prevent overload)
     * @param severity optional severity filter (DEBUG/INFO/WARN/ERROR/CRITICAL); null = all
     * @param search   optional free-text; matched against message, eventType, source; null = all
     */
    public Page<AuditEventResponse> findAllAuditEvents(int page, int size, String severity, String search) {
        int cappedSize = Math.min(size, 200);
        String sev = (severity == null || severity.isBlank()) ? null : severity.toUpperCase();
        String q   = (search   == null || search.isBlank())   ? null : search.trim();
        // No Sort in PageRequest — the native SQL already orders by occurred_at DESC.
        // Passing a Sort with a Java field name causes Hibernate to append
        // ", e.occurredAt desc" which PostgreSQL rejects (unknown column).
        PageRequest pageable = PageRequest.of(page, cappedSize);
        return auditEventRepository.findAllFiltered(sev, q, pageable)
            .map(AuditEventResponse::from);
    }
}
