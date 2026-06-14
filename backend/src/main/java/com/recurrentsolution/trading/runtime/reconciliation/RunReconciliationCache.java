package com.recurrentsolution.trading.runtime.reconciliation;

import com.recurrentsolution.trading.domain.reconciliation.ReconciliationResult;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Last reconciliation compare result per run — surfaced to the REST API for recovery UI.
 */
@Component
public class RunReconciliationCache {

    private final ConcurrentHashMap<UUID, ReconciliationResult> lastResultByRunId = new ConcurrentHashMap<>();

    public void put(UUID runId, ReconciliationResult result) {
        if (runId != null && result != null) {
            lastResultByRunId.put(runId, result);
        }
    }

    public Optional<ReconciliationResult> get(UUID runId) {
        return Optional.ofNullable(lastResultByRunId.get(runId));
    }

    public void evict(UUID runId) {
        if (runId != null) {
            lastResultByRunId.remove(runId);
        }
    }
}
