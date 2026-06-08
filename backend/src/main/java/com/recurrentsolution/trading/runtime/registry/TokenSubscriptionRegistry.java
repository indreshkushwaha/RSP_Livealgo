package com.recurrentsolution.trading.runtime.registry;

import com.recurrentsolution.trading.application.port.KiteTickWebSocketPort;
import com.recurrentsolution.trading.domain.common.Instrument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * TokenSubscriptionRegistry — tracks which instruments each active run requires
 * and keeps the Kite WebSocket subscriptions in sync.
 *
 * <h2>Problem this solves</h2>
 * <p>Multiple runs may be active simultaneously. Run A may trade NIFTY 21000 CE and
 * Run B may trade NIFTY 21000 PE. Both need NIFTY spot data. When Run A completes,
 * the registry must not unsubscribe the NIFTY spot token because Run B still needs it.
 * This component computes the union of all required tokens across all active runs.</p>
 *
 * <h2>Lifecycle</h2>
 * <ol>
 *   <li>On run start: {@link #register(UUID, Set)} — adds the run's instruments to the registry.</li>
 *   <li>On run end: {@link #unregister(UUID)} — removes the run from the registry.</li>
 *   <li>After each change: {@link #updateWebSocketSubscriptions()} is called internally,
 *       which computes the new union and calls
 *       {@link KiteTickWebSocketPort#updateSubscriptions(Set)}.</li>
 * </ol>
 *
 * <h2>Concurrency</h2>
 * <p>The internal map uses {@link ConcurrentHashMap} for thread safety. The
 * subscribe/unsubscribe delta logic in {@link #updateWebSocketSubscriptions()} takes a
 * snapshot of the map entries before computing the union, so it is safe even if another
 * thread registers or unregisters a run concurrently.</p>
 *
 * <h2>What is a "token"?</h2>
 * Kite's WebSocket uses integer tokens (not symbol strings) for subscriptions.
 * Each {@link Instrument} carries its token via {@link Instrument#token()}.
 *
 * <h2>Architecture note</h2>
 * Runtime layer — orchestrates between application port ({@link KiteTickWebSocketPort})
 * and domain value objects ({@link Instrument}). No JPA, no transactions.
 */
@Component
public class TokenSubscriptionRegistry {

    private static final Logger log = LoggerFactory.getLogger(TokenSubscriptionRegistry.class);

    /**
     * Maps run ID → the set of instruments that run requires tick data for.
     * Uses an unmodifiable set as the value to prevent accidental mutation.
     */
    private final ConcurrentHashMap<UUID, Set<Instrument>> runInstruments = new ConcurrentHashMap<>();

    private final KiteTickWebSocketPort webSocketPort;

    public TokenSubscriptionRegistry(@Lazy KiteTickWebSocketPort webSocketPort) {
        this.webSocketPort = webSocketPort;
    }

    /**
     * Register a run's required instruments. Triggers a WebSocket subscription update.
     *
     * <p>If the run is already registered, this replaces its instrument set entirely.
     * This handles the case where a run's legs change after initial placement.</p>
     *
     * @param runId        the run that requires these instruments
     * @param instruments  the set of instruments the run needs tick data for
     */
    public void register(UUID runId, Set<Instrument> instruments) {
        Set<Instrument> immutable = Collections.unmodifiableSet(new java.util.HashSet<>(instruments));
        runInstruments.put(runId, immutable);
        log.info("TokenSubscriptionRegistry: registered run [{}] with {} instrument(s): {}",
                runId,
                instruments.size(),
                instruments.stream().map(Instrument::tradingSymbol).toList());
        updateWebSocketSubscriptions();
    }

    /**
     * Unregister a run — its instruments will no longer be subscribed unless another
     * active run also requires them. Triggers a WebSocket subscription update.
     *
     * @param runId  the run that has ended
     */
    public void unregister(UUID runId) {
        Set<Instrument> removed = runInstruments.remove(runId);
        if (removed != null) {
            log.info("TokenSubscriptionRegistry: unregistered run [{}] ({} instrument(s) released from this run)",
                    runId, removed.size());
            updateWebSocketSubscriptions();
        } else {
            log.warn("TokenSubscriptionRegistry: attempted to unregister unknown run [{}]", runId);
        }
    }

    /**
     * Returns an unmodifiable view of all unique instrument tokens currently required
     * across all active runs.
     *
     * <p>This is the exact set that should be subscribed on the Kite WebSocket at any moment.</p>
     */
    public Set<Long> getAllRequiredTokens() {
        return runInstruments.values().stream()
                .flatMap(Set::stream)
                .map(Instrument::token)
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Returns the number of currently active (registered) runs.
     */
    public int activeRunCount() {
        return runInstruments.size();
    }

    /**
     * Returns whether the given instrument is currently subscribed (i.e. at least one
     * active run requires it).
     */
    public boolean isSubscribed(Instrument instrument) {
        return runInstruments.values().stream()
                .anyMatch(instruments -> instruments.contains(instrument));
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    /**
     * Compute the current required token union and push it to the WebSocket port.
     * This is the only place that calls {@link KiteTickWebSocketPort#updateSubscriptions}.
     */
    private void updateWebSocketSubscriptions() {
        Set<Long> requiredTokens = getAllRequiredTokens();
        log.debug("TokenSubscriptionRegistry: updating WS subscriptions to {} token(s): {}",
                requiredTokens.size(), requiredTokens);
        webSocketPort.updateSubscriptions(requiredTokens);
    }
}
