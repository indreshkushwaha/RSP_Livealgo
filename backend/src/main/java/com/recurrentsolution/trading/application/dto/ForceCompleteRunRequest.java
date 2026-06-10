package com.recurrentsolution.trading.application.dto;

/**
 * ForceCompleteRunRequest — body for {@code POST /v1/runs/{id}/force-complete}.
 *
 * @param initiatedBy  who initiated the force-complete (user email)
 * @param reason       human-readable reason stored in the audit log
 */
public record ForceCompleteRunRequest(String initiatedBy, String reason) {
    public ForceCompleteRunRequest {
        if (initiatedBy == null || initiatedBy.isBlank())
            throw new IllegalArgumentException("initiatedBy must not be blank");
        if (reason == null || reason.isBlank())
            throw new IllegalArgumentException("reason must not be blank");
    }
}
