package com.recurrentsolution.trading.domain.reconciliation;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Ordered list of recovery steps for a run, produced by {@code RecoveryPlanner}.
 */
public record RecoveryPlan(
        UUID runId,
        List<RecoveryStep> steps,
        String triggerSource
) {
    public RecoveryPlan {
        Objects.requireNonNull(runId, "runId must not be null");
        Objects.requireNonNull(steps, "steps must not be null");
        Objects.requireNonNull(triggerSource, "triggerSource must not be null");
        steps = List.copyOf(steps);
    }

    public boolean isEmpty() {
        return steps.isEmpty();
    }
}
