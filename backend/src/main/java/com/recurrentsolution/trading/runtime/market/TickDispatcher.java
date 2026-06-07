package com.recurrentsolution.trading.runtime.market;

import com.recurrentsolution.trading.domain.common.Quote;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * TickDispatcher — the central hub for inbound market tick data.
 *
 * <h2>Responsibility</h2>
 * <p>Every tick arriving from the Kite WebSocket passes through this component. It does
 * exactly two things, in order:</p>
 * <ol>
 *   <li>Store the tick in {@link QuoteCache} (atomic reference replacement).</li>
 *   <li>Notify all registered {@link TickListener}s.</li>
 * </ol>
 *
 * <h2>Threading model</h2>
 * <p>{@link #dispatch(Quote)} is called from the Kite WebSocket callback thread. It must
 * return as quickly as possible. The listener list uses {@link CopyOnWriteArrayList} to
 * support safe iteration while a listener may register or unregister concurrently (rare,
 * but possible at startup/shutdown). The read-iteration case (every tick) never blocks,
 * which is critical for throughput.</p>
 *
 * <p>Each {@link TickListener} implementation is responsible for its own thread
 * management. {@code RunOrchestrator} (Phase 15) will use a single-threaded executor
 * per run to serialise strategy evaluation.</p>
 *
 * <h2>Drop policy</h2>
 * <p>If a listener throws, the exception is caught and logged but does NOT prevent other
 * listeners from receiving the tick. This is critical: a bug in one listener must not
 * halt the entire tick pipeline for all other active runs.</p>
 *
 * <h2>Metrics</h2>
 * {@link #getTotalTicksDispatched()} is exposed for health checks and Actuator metrics
 * (wired in Phase 13).
 *
 * <h2>Architecture note</h2>
 * Runtime layer — pure Spring bean, no JPA, no database, no I/O other than log calls.
 */
@Component
public class TickDispatcher {

    private static final Logger log = LoggerFactory.getLogger(TickDispatcher.class);

    private final QuoteCache quoteCache;
    private final List<TickListener> listeners;
    private final AtomicLong totalTicksDispatched = new AtomicLong(0);

    /**
     * Spring constructor-injection.
     *
     * @param quoteCache  the shared quote cache to update on each tick
     * @param listeners   all {@link TickListener} beans in the application context —
     *                    Spring injects the full list automatically
     */
    public TickDispatcher(QuoteCache quoteCache, List<TickListener> listeners) {
        this.quoteCache = quoteCache;
        this.listeners  = new CopyOnWriteArrayList<>(listeners);
        log.info("TickDispatcher initialised with {} listener(s): {}",
                listeners.size(),
                listeners.stream()
                         .map(l -> l.getClass().getSimpleName())
                         .toList());
    }

    /**
     * Accept a new tick from the Kite WebSocket adapter.
     *
     * <p>Stores the quote in the cache and notifies all listeners. Any listener that
     * throws is logged but does not block subsequent listeners.</p>
     *
     * @param quote  the incoming tick — never null
     */
    public void dispatch(Quote quote) {
        // 1. Atomic cache update — readers always see a complete Quote reference.
        quoteCache.put(quote);

        // 2. Notify all listeners, isolating failures per-listener.
        for (TickListener listener : listeners) {
            try {
                listener.onTick(quote);
            } catch (Exception e) {
                log.error("TickListener [{}] threw on tick for [{}]: {}",
                        listener.getClass().getSimpleName(),
                        quote.instrument().tradingSymbol(),
                        e.getMessage(), e);
            }
        }

        totalTicksDispatched.incrementAndGet();
    }

    /**
     * Register an additional listener at runtime. Typically called from tests or from
     * components that are initialised after the application context starts.
     *
     * <p>This method is thread-safe (backed by {@link CopyOnWriteArrayList}).</p>
     *
     * @param listener  the listener to add — must not be null
     */
    public void addListener(TickListener listener) {
        listeners.add(listener);
        log.info("TickDispatcher: registered new listener [{}]", listener.getClass().getSimpleName());
    }

    /**
     * Remove a previously registered listener. Safe to call from any thread.
     *
     * @param listener  the listener to remove
     */
    public void removeListener(TickListener listener) {
        boolean removed = listeners.remove(listener);
        if (removed) {
            log.info("TickDispatcher: unregistered listener [{}]", listener.getClass().getSimpleName());
        }
    }

    /**
     * Total number of ticks dispatched since application startup.
     * Used for health monitoring and rate metrics.
     */
    public long getTotalTicksDispatched() {
        return totalTicksDispatched.get();
    }

    /** Returns the current number of registered listeners. */
    public int listenerCount() {
        return listeners.size();
    }
}
