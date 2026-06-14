package com.recurrentsolution.trading.application.dto;

import com.recurrentsolution.trading.domain.reconciliation.ReconciliationResult;
import com.recurrentsolution.trading.domain.reconciliation.ReconciliationStatus;

import java.time.Instant;
import java.util.List;

/**
 * On-demand reconciliation compare result for a single run.
 */
public record ReconciliationStatusResponse(
        ReconciliationStatus status,
        Instant comparedAt,
        List<MismatchResponse> mismatches
) {
    public static ReconciliationStatusResponse from(ReconciliationResult result) {
        List<MismatchResponse> items = result.mismatches().stream()
                .map(MismatchResponse::from)
                .toList();
        return new ReconciliationStatusResponse(result.status(), result.comparedAt(), items);
    }
}
