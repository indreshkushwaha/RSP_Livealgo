package com.recurrentsolution.trading.runtime.market;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Quote;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * QuoteCache — thread-safe, in-memory store of the latest market tick per instrument.
 *
 * <h2>Design rationale</h2>
 * <p>Kite's WebSocket tick feed fires at 100–200ms intervals for each subscribed token.
 * Rather than passing each tick directly through the entire processing chain synchronously,
 * the tick is first stored here (atomic reference replacement), and then downstream
 * consumers (strategy evaluation, P&amp;L mark-to-market) read the latest known price at
 * the moment they need it.</p>
 *
 * <h2>Concurrency model</h2>
 * <ul>
 *   <li><strong>Writer</strong>: one — {@link TickDispatcher} on the Kite WebSocket callback thread.</li>
 *   <li><strong>Readers</strong>: many — {@code RunOrchestrator} (Phase 15) on its own thread,
 *       reconciliation scheduler on the Spring scheduler thread, REST controllers for
 *       mark-to-market snapshots.</li>
 * </ul>
 * {@link ConcurrentHashMap#put} provides the required atomic reference replacement — there is no
 * risk of a reader observing a partially-constructed {@link Quote} because quotes are immutable
 * value objects and the map only stores fully-constructed references.
 *
 * <h2>Snapshot semantics</h2>
 * {@link #snapshot()} returns a shallow, immutable copy of the entire cache at a single point
 * in time. This is safe to pass to strategy evaluation because {@link Quote} is immutable — no
 * tick arriving after the snapshot is taken can mutate an already-returned {@code Quote} object.
 *
 * <h2>Missing quote behaviour</h2>
 * {@link #get(Instrument)} returns {@link Optional#empty()} if no tick has been received yet.
 * Callers must handle this case: an absent quote means the instrument has not ticked since
 * the WebSocket connected (e.g. pre-market, circuit breaker, or delayed subscription).
 *
 * <h2>Architecture note</h2>
 * Runtime layer — reads from the {@link com.recurrentsolution.trading.domain.common} value objects
 * directly. Has no Spring Data, no transactions, no I/O.
 */
@Component
public class QuoteCache {

    private static final Logger log = LoggerFactory.getLogger(QuoteCache.class);

    private final ConcurrentHashMap<Instrument, Quote> cache = new ConcurrentHashMap<>();

    /**
     * Atomically stores the latest quote, replacing any previously cached quote for the
     * same instrument. This is the only write path; called exclusively by {@link TickDispatcher}.
     *
     * @param quote  the freshly received quote — must not be null
     */
    public void put(Quote quote) {
        Quote previous = cache.put(quote.instrument(), quote);
        if (log.isTraceEnabled()) {
            log.trace("QuoteCache updated [{}] ltp={} (was={})",
                    quote.instrument().tradingSymbol(),
                    quote.lastTradedPrice(),
                    previous != null ? previous.lastTradedPrice() : "none");
        }
    }

    /**
     * Returns the latest cached quote for the given instrument, or empty if no tick has
     * been received yet.
     *
     * @param instrument  the instrument to look up
     * @return an {@link Optional} containing the latest quote, or empty
     */
    public Optional<Quote> get(Instrument instrument) {
        return Optional.ofNullable(cache.get(instrument));
    }

    /**
     * Returns an immutable snapshot of all currently cached quotes.
     *
     * <p>The returned map is a point-in-time copy — ticks arriving after this call will
     * not be reflected in it. Because {@link Quote} is immutable, the values themselves
     * are safe to share without further copying.</p>
     *
     * @return an unmodifiable view of the current quote cache; never null, may be empty
     */
    public Map<Instrument, Quote> snapshot() {
        return Map.copyOf(cache);
    }

    /**
     * Returns the number of instruments currently tracked in this cache.
     * Useful for health checks and logging.
     */
    public int size() {
        return cache.size();
    }

    /**
     * Removes all cached quotes. Called when the broker session is disconnected so that
     * stale prices are not used by the next session.
     */
    public void clear() {
        int cleared = cache.size();
        cache.clear();
        log.info("QuoteCache cleared ({} instruments)", cleared);
    }
}
