package com.recurrentsolution.trading.domain.reconciliation;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Result of comparing {@link RunAggregateSnapshot} against {@link BrokerStateSnapshot}.
 */
public record ReconciliationResult(
        ReconciliationStatus status,
        List<Mismatch> mismatches,
        Instant comparedAt
) {
    public ReconciliationResult {
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(mismatches, "mismatches must not be null");
        Objects.requireNonNull(comparedAt, "comparedAt must not be null");
        mismatches = List.copyOf(mismatches);
    }

    public static ReconciliationResult matched(Instant comparedAt) {
        return new ReconciliationResult(ReconciliationStatus.MATCHED, List.of(), comparedAt);
    }

    public static ReconciliationResult mismatch(List<Mismatch> mismatches, Instant comparedAt) {
        return new ReconciliationResult(ReconciliationStatus.MISMATCH, mismatches, comparedAt);
    }

    public boolean isMatched() {
        return status == ReconciliationStatus.MATCHED;
    }
}
