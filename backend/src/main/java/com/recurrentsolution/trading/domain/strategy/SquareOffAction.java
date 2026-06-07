package com.recurrentsolution.trading.domain.strategy;

/**
 * SquareOffAction — the strategy wants to close all open positions in the Run.
 *
 * <h2>When is this returned?</h2>
 * <ul>
 *   <li>The unrealised P&L has breached the {@code max_loss_limit} configured on the Run</li>
 *   <li>The strategy's profit-target has been hit</li>
 *   <li>A manual square-off was requested by the operator (propagated through the orchestrator)</li>
 *   <li>Expiry time is approaching (strategy-specific time logic)</li>
 * </ul>
 *
 * <h2>What does the RunOrchestrator do with it?</h2>
 * <ol>
 *   <li>Validates the Run is in {@code ACTIVE} state</li>
 *   <li>Transitions Run to {@code SQUARING_OFF}</li>
 *   <li>For every open Leg, places an exit order via the BrokerClient</li>
 *   <li>When all exit orders confirm fills, transitions Run to {@code COMPLETED}</li>
 * </ol>
 *
 * @param reason  Human-readable description of why square-off was triggered.
 *                Stored in the AuditEvent for observability.
 */
public record SquareOffAction(String reason) implements StrategyAction {

    public SquareOffAction {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("SquareOffAction must have a non-blank reason");
        }
    }
}
