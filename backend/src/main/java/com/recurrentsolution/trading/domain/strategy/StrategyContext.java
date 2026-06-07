package com.recurrentsolution.trading.domain.strategy;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.run.RunStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * StrategyContext — a read-only projection of a Run exposed to Strategy implementations.
 *
 * <h2>Why not pass the Run entity directly?</h2>
 * <p>The {@code Run} entity (Phase 7) will be a JPA-managed entity with mutable state.
 * Passing it directly to a {@code Strategy} creates two problems:</p>
 * <ol>
 *   <li>The strategy could accidentally mutate run state directly, bypassing the
 *       {@code RunOrchestrator}'s Single Writer constraint.</li>
 *   <li>Accessing lazy-loaded JPA collections inside a strategy would risk
 *       {@code LazyInitializationException} when the strategy is invoked outside
 *       a transaction.</li>
 * </ol>
 *
 * <p>An interface exposes exactly the data the strategy needs, nothing more.
 * The {@code RunOrchestrator} constructs a concrete instance from the Run entity
 * before calling the strategy, ensuring all data is eagerly available.</p>
 *
 * <h2>Architecture note</h2>
 * Domain layer — ZERO Spring/JPA/broker imports. The concrete implementation lives
 * in the {@code runtime} layer where the Run entity is accessible.
 */
public interface StrategyContext {

    /** Unique identifier of the run. */
    UUID runId();

    /** Current lifecycle status. */
    RunStatus status();

    /** Name of the underlying index/stock (e.g. {@code NIFTY}, {@code BANKNIFTY}). */
    String targetInstrument();

    /** Options expiry date for all legs in this run. */
    LocalDate expiryDate();

    /** Total quantity traded per leg (lots × quantity_per_lot). */
    int totalQuantity();

    /** The maximum allowed loss before the strategy must square off. */
    Money maxLossLimit();

    /** Current unrealised P&L (mark-to-market). Updated on every tick. */
    Money unrealisedPnl();

    /** Current realised P&L (from closed legs). */
    Money realisedPnl();

    /** Convenience: unrealised + realised. */
    default Money totalPnl() {
        return unrealisedPnl().add(realisedPnl());
    }

    /** Returns true if total P&L has breached the max loss limit. */
    default boolean isMaxLossBreached() {
        return totalPnl().isLessThan(maxLossLimit().negate());
    }

    /**
     * All instruments subscribed for this run's legs.
     * The strategy uses this list to look up quotes from the incoming quote map.
     */
    List<Instrument> subscribedInstruments();

    /** Number of legs currently in OPEN state. */
    int openLegCount();

    /** Number of legs currently in CLOSED state. */
    int closedLegCount();
}
