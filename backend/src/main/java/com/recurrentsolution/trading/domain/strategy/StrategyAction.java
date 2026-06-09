package com.recurrentsolution.trading.domain.strategy;

/**
 * StrategyAction — sealed supertype for all decisions a Strategy can make.
 *
 * <h2>The core architectural principle</h2>
 * A {@link Strategy} evaluates the current market state and returns a
 * {@code StrategyAction}. It NEVER calls the broker directly. The
 * {@code RunOrchestrator} (in the {@code runtime} layer) receives the action
 * and dispatches it to the execution layer.
 *
 * <p>This separation ensures:</p>
 * <ul>
 *   <li>Strategy logic is 100% unit-testable with no broker mock needed</li>
 *   <li>Execution logic is centralised in one place (RunOrchestrator)</li>
 *   <li>Strategy decisions are inspectable/loggable as plain Java objects</li>
 * </ul>
 *
 * <h2>Sealed hierarchy</h2>
 * The {@code sealed} keyword combined with {@code permits} means that any code
 * using a {@code StrategyAction} can use an exhaustive {@code switch} expression,
 * and the compiler will verify that all cases are handled. This prevents silent
 * no-ops when a new action type is added.
 *
 * <pre>
 * StrategyAction (sealed)
 *   ├─ NoOpAction          — do nothing this tick
 *   ├─ EnterSpreadAction   — place entry orders for all legs
 *   ├─ SquareOffAction     — close all positions
 *   ├─ RollPairAction      — roll one CE/PE pair to new strikes
 *   ├─ ClosePairAction     — final close of one CE/PE pair
 *   └─ RecoveryAction      — enter recovery mode
 * </pre>
 *
 * <h2>Architecture note</h2>
 * Domain layer — ZERO Spring/JPA/broker imports.
 */
public sealed interface StrategyAction
        permits NoOpAction, EnterSpreadAction, SquareOffAction, RollPairAction, ClosePairAction, RecoveryAction {
}
