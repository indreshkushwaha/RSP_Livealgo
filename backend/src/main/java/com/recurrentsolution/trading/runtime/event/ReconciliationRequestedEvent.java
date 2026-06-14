package com.recurrentsolution.trading.runtime.event;

import com.recurrentsolution.trading.domain.reconciliation.ReconciliationTrigger;

import java.util.Objects;
import java.util.UUID;

/**
 * Signals that a run should be reconciled against broker truth.
 */
public record ReconciliationRequestedEvent(
        UUID runId,
        ReconciliationTrigger trigger
) {
    public ReconciliationRequestedEvent {
        Objects.requireNonNull(runId, "runId must not be null");
        Objects.requireNonNull(trigger, "trigger must not be null");
    }
}
