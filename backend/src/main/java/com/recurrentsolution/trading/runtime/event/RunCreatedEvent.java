package com.recurrentsolution.trading.runtime.event;

import java.util.Objects;
import java.util.UUID;

/**
 * Published when a new run is persisted and should be registered in the orchestrator cache.
 */
public record RunCreatedEvent(UUID runId) {
    public RunCreatedEvent {
        Objects.requireNonNull(runId, "runId must not be null");
    }
}
