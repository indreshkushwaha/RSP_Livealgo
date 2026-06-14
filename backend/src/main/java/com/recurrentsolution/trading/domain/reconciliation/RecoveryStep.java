package com.recurrentsolution.trading.domain.reconciliation;

import java.util.Map;
import java.util.Objects;

/**
 * A single recovery action to be executed by the orchestrator.
 */
public record RecoveryStep(
        RecoveryStepType type,
        String description,
        Map<String, String> params
) {
    public RecoveryStep {
        Objects.requireNonNull(type, "type must not be null");
        Objects.requireNonNull(description, "description must not be null");
        Objects.requireNonNull(params, "params must not be null");
        params = Map.copyOf(params);
    }

    public static RecoveryStep of(RecoveryStepType type, String description) {
        return new RecoveryStep(type, description, Map.of());
    }

    public static RecoveryStep of(RecoveryStepType type, String description, Map<String, String> params) {
        return new RecoveryStep(type, description, params);
    }
}
