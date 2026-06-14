package com.recurrentsolution.trading.application.dto;

/**
 * Body for {@code POST /v1/runs/{id}/recover}.
 */
public record RecoverRunRequest(
        RecoveryAction action,
        String initiatedBy,
        String reason
) {
    public RecoverRunRequest {
        if (action == null) {
            throw new IllegalArgumentException("action must not be null");
        }
        if (initiatedBy == null || initiatedBy.isBlank()) {
            throw new IllegalArgumentException("initiatedBy must not be blank");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("reason must not be blank");
        }
    }

    public enum RecoveryAction {
        SYNC_MISSING,
        SQUARE_OFF,
        FORCE_COMPLETE
    }
}
