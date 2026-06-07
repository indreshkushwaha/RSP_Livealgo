package com.recurrentsolution.trading.domain.strategy;

/**
 * RecoveryAction — an entry or exit order has failed and the strategy wants
 * the system to enter recovery mode.
 *
 * <h2>When is this returned?</h2>
 * This action is not returned by a strategy's normal tick evaluation.
 * It is returned by the broker callback path when the {@code RunOrchestrator}
 * receives an order rejection or timeout notification from Kite, and delegates
 * the decision to the strategy's {@code onOrderFailure()} method.
 *
 * <h2>What does the RunOrchestrator do with it?</h2>
 * <ol>
 *   <li>Transitions Run from {@code ACTIVE} → {@code RECOVERY_PENDING}</li>
 *   <li>Pauses tick-driven strategy evaluation</li>
 *   <li>Dispatches to the {@code RecoveryExecutor} which attempts retries/hedges</li>
 *   <li>If recovery succeeds → transitions to {@code DEGRADED} (human review)</li>
 *   <li>If recovery fails → transitions to {@code MANUAL_INTERVENTION_REQUIRED}</li>
 * </ol>
 *
 * @param failedOrderId   The broker order ID that failed — used by the recovery executor
 *                        to know which position is missing.
 * @param reason          Human-readable failure description for the audit log.
 * @param retryAllowed    Whether the recovery executor should attempt an order retry.
 *                        If false, it should hedge instead of retrying.
 */
public record RecoveryAction(
        String  failedOrderId,
        String  reason,
        boolean retryAllowed
) implements StrategyAction {

    public RecoveryAction {
        if (failedOrderId == null || failedOrderId.isBlank()) {
            throw new IllegalArgumentException("RecoveryAction requires a non-blank failedOrderId");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("RecoveryAction requires a non-blank reason");
        }
    }
}
