package com.recurrentsolution.trading.domain.strategy;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Quote;

import java.util.Map;

/**
 * Strategy — the domain interface every trading strategy must implement.
 *
 * <h2>The Contract</h2>
 * A {@code Strategy} is a pure function from market data to a {@link StrategyAction}.
 * It MUST NOT:
 * <ul>
 *   <li>Call the broker API</li>
 *   <li>Write to the database</li>
 *   <li>Have side effects</li>
 *   <li>Block the calling thread (I/O, sleep, locks)</li>
 * </ul>
 * It MUST:
 * <ul>
 *   <li>Return within a few microseconds — it is called on every market tick</li>
 *   <li>Be deterministic for the same inputs</li>
 *   <li>Return {@link NoOpAction#INSTANCE} when no action is required</li>
 * </ul>
 *
 * <h2>Why an interface, not an abstract class?</h2>
 * Strategies can be implemented in multiple ways — stateful (tracking premium at entry),
 * stateless (pure price logic), ML-driven, or rules-based. An interface imposes no
 * implementation constraints, allowing any combination.
 *
 * <h2>Tick evaluation flow</h2>
 * <pre>
 * Kite WS → TickReceiver → QuoteCache → TickDispatcher
 *         → RunOrchestrator.onTick(run, quotes)
 *         → strategy.evaluate(run, quotes)   ← YOU ARE HERE
 *         → StrategyAction
 *         → RunOrchestrator dispatches action
 * </pre>
 *
 * <h2>Order failure callback</h2>
 * When an order placed by the {@code RunOrchestrator} is rejected or times out,
 * the orchestrator calls {@link #onOrderFailure} to let the strategy decide
 * whether to retry, hedge, or abandon.
 *
 * <h2>Architecture note</h2>
 * Domain layer — ZERO Spring/JPA/broker imports. Implementations of this interface
 * are registered in the {@code runtime} or {@code infrastructure} layer and injected
 * into the orchestrator. The domain layer only knows the interface.
 */
public interface Strategy {

    /**
     * A short, human-readable name for this strategy.
     * Used for logging, audit events, and the {@code strategy_name} column on the Run.
     * Must be stable across restarts — it is persisted to the database.
     *
     * <p>Example: {@code "IronCondor_Delta0.3"}</p>
     */
    String name();

    /**
     * Evaluate the current market state and return the appropriate action.
     *
     * <p>Called on every tick for runs whose status is in an operational state
     * ({@code AWAITING_ENTRY} or {@code ACTIVE}).</p>
     *
     * <p>The {@code quotes} map contains the latest snapshot for every instrument
     * the run's legs are subscribed to. The map is unmodifiable — any attempt to
     * mutate it will throw {@link UnsupportedOperationException}.</p>
     *
     * @param context  The {@link StrategyContext} containing the run and its legs.
     *                 Passed as a read-only view — strategies must not mutate it.
     * @param quotes   Latest market quotes keyed by {@link Instrument}.
     * @return a {@link StrategyAction} — never {@code null}. Return {@link NoOpAction#INSTANCE}
     *         if no action is required this tick.
     */
    StrategyAction evaluate(StrategyContext context, Map<Instrument, Quote> quotes);

    /**
     * Called when a broker order placed by the RunOrchestrator is rejected or times out.
     *
     * <p>The strategy can inspect the failure and decide how to recover:</p>
     * <ul>
     *   <li>Return {@link RecoveryAction} with {@code retryAllowed=true} to retry the order</li>
     *   <li>Return {@link RecoveryAction} with {@code retryAllowed=false} to request a hedge</li>
     *   <li>Return {@link SquareOffAction} to abort the entire run on order failure</li>
     * </ul>
     *
     * @param context       The current run context.
     * @param failedOrderId The broker order ID that failed.
     * @param reason        Reason string from the broker rejection message.
     * @return a {@link StrategyAction} — must not be {@link NoOpAction}.
     */
    default StrategyAction onOrderFailure(StrategyContext context, String failedOrderId, String reason) {
        // Default conservative behaviour: enter recovery with retry allowed.
        return new RecoveryAction(failedOrderId, reason, true);
    }
}
