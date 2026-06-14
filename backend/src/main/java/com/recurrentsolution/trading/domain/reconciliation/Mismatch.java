package com.recurrentsolution.trading.domain.reconciliation;

import java.util.Objects;
import java.util.UUID;

/**
 * A single detected divergence between aggregate and broker snapshots.
 */
public record Mismatch(
        MismatchType type,
        String description,
        UUID legId,
        String brokerOrderId
) {
    public Mismatch {
        Objects.requireNonNull(type, "type must not be null");
        Objects.requireNonNull(description, "description must not be null");
    }

    public static Mismatch of(MismatchType type, String description) {
        return new Mismatch(type, description, null, null);
    }

    public static Mismatch forLeg(MismatchType type, String description, UUID legId) {
        return new Mismatch(type, description, legId, null);
    }

    public static Mismatch forOrder(MismatchType type, String description, String brokerOrderId) {
        return new Mismatch(type, description, null, brokerOrderId);
    }
}
