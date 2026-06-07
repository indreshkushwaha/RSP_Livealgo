package com.recurrentsolution.trading.runtime.market;

import com.recurrentsolution.trading.domain.common.Quote;

/**
 * TickListener — callback interface for components that react to live market ticks.
 *
 * <h2>Why an interface instead of a direct call?</h2>
 * <p>{@link TickDispatcher} must not import {@code RunOrchestrator} directly — that would create
 * a hard compile-time dependency from the market sub-package into the orchestrator sub-package.
 * Using this interface keeps the coupling abstract: {@code TickDispatcher} knows only about
 * {@code TickListener}s, and {@code RunOrchestrator} (Phase 15) registers itself at startup
 * by implementing this interface.</p>
 *
 * <h2>Threading contract</h2>
 * <p>Implementations MUST be safe to call from the Kite WebSocket callback thread. In practice
 * this means the implementation must either:</p>
 * <ul>
 *   <li>Complete quickly (e.g. enqueue the tick into a {@link java.util.concurrent.BlockingQueue}), or</li>
 *   <li>Hand off to a dedicated thread pool and return immediately.</li>
 * </ul>
 * Blocking the WebSocket callback thread will delay tick processing for all subscribers and
 * may cause the Kite WebSocket client to buffer or drop ticks.
 *
 * <h2>Registered listeners</h2>
 * <ul>
 *   <li>{@code RunOrchestrator} (Phase 15) — evaluates strategies for all active runs</li>
 * </ul>
 *
 * <h2>Architecture note</h2>
 * Runtime layer — this interface lives alongside {@link TickDispatcher} and is implemented by
 * higher-level runtime components. It has no Spring or JPA dependencies.
 */
public interface TickListener {

    /**
     * Called by {@link TickDispatcher} after a new tick has been stored in {@link QuoteCache}.
     *
     * <p>The {@code quote} parameter is immutable and safe to reference after this method
     * returns — it will not be mutated. However, by the time the implementation acts on it,
     * a newer quote may already exist in {@link QuoteCache}. Implementations that need the
     * absolute latest price should always read from the cache, not store the quote parameter.</p>
     *
     * @param quote  the freshly received market tick — never null
     */
    void onTick(Quote quote);
}
