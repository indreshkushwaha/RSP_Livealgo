package com.recurrentsolution.trading.runtime.registry;

import com.recurrentsolution.trading.application.port.KiteTickWebSocketPort;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.runtime.market.BenchmarkIndexService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * TokenSubscriptionRegistry — tracks which instruments each active run requires
 * and keeps the Kite WebSocket subscriptions in sync.
 *
 * <p>Benchmark indices from {@link BenchmarkIndexService} are always included in the
 * subscription union, even when no runs are active.</p>
 */
@Component
public class TokenSubscriptionRegistry {

    private static final Logger log = LoggerFactory.getLogger(TokenSubscriptionRegistry.class);

    private final ConcurrentHashMap<UUID, Set<Instrument>> runInstruments = new ConcurrentHashMap<>();

    private final KiteTickWebSocketPort webSocketPort;
    private final BenchmarkIndexService benchmarkIndexService;

    public TokenSubscriptionRegistry(
            @Lazy KiteTickWebSocketPort webSocketPort,
            @Lazy BenchmarkIndexService benchmarkIndexService) {
        this.webSocketPort = webSocketPort;
        this.benchmarkIndexService = benchmarkIndexService;
    }

    /**
     * Register a run's required instruments. Triggers a WebSocket subscription update.
     */
    public void register(UUID runId, Set<Instrument> instruments) {
        Set<Instrument> immutable = Collections.unmodifiableSet(new HashSet<>(instruments));
        runInstruments.put(runId, immutable);
        for (Instrument instrument : instruments) {
            webSocketPort.registerInstrument(instrument);
        }
        log.info("TokenSubscriptionRegistry: registered run [{}] with {} instrument(s): {}",
                runId,
                instruments.size(),
                instruments.stream().map(Instrument::tradingSymbol).toList());
        updateWebSocketSubscriptions();
    }

    /**
     * Unregister a run — its instruments will no longer be subscribed unless another
     * active run also requires them. Triggers a WebSocket subscription update.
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
     * Recompute and push the current subscription union to the WebSocket port.
     * Called after broker session activation to ensure benchmark indices are subscribed.
     */
    public void refreshSubscriptions() {
        updateWebSocketSubscriptions();
    }

    /**
     * Returns benchmark tokens plus all unique instrument tokens required by active runs.
     */
    public Set<Long> getAllRequiredTokens() {
        Set<Long> tokens = new HashSet<>(benchmarkIndexService.getBenchmarkTokens());
        runInstruments.values().stream()
                .flatMap(Set::stream)
                .map(Instrument::token)
                .forEach(tokens::add);
        return Collections.unmodifiableSet(tokens);
    }

    public int activeRunCount() {
        return runInstruments.size();
    }

    public boolean isSubscribed(Instrument instrument) {
        if (benchmarkIndexService.getBenchmarkInstruments().contains(instrument)) {
            return true;
        }
        return runInstruments.values().stream()
                .anyMatch(instruments -> instruments.contains(instrument));
    }

    public Set<Instrument> getInstrumentsForRun(UUID runId) {
        Set<Instrument> instruments = runInstruments.get(runId);
        return instruments != null ? instruments : Set.of();
    }

    /** True when this run should react to a tick on {@code instrument}. */
    public boolean runSubscribesTo(UUID runId, Instrument instrument) {
        Set<Instrument> instruments = runInstruments.get(runId);
        if (instruments != null && !instruments.isEmpty()) {
            return instruments.contains(instrument);
        }
        return benchmarkIndexService.getBenchmarkInstruments().contains(instrument);
    }

    private void updateWebSocketSubscriptions() {
        Set<Long> requiredTokens = getAllRequiredTokens();
        log.debug("TokenSubscriptionRegistry: updating WS subscriptions to {} token(s): {}",
                requiredTokens.size(), requiredTokens);
        webSocketPort.updateSubscriptions(requiredTokens);
    }
}
