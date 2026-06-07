package com.recurrentsolution.trading.application.dto;

/**
 * SquareOffRunRequest — body for {@code POST /v1/runs/{id}/square-off}.
 *
 * @param initiatedBy  who initiated the square-off (user email or "SYSTEM")
 * @param reason       human-readable reason stored in the audit log
 */
public record SquareOffRunRequest(String initiatedBy, String reason) {
    public SquareOffRunRequest {
        if (initiatedBy == null || initiatedBy.isBlank())
            throw new IllegalArgumentException("initiatedBy must not be blank");
        if (reason == null || reason.isBlank())
            throw new IllegalArgumentException("reason must not be blank");
    }
}
