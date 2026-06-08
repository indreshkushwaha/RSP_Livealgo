package com.recurrentsolution.trading.runtime.market;

import com.recurrentsolution.trading.application.port.KiteTickWebSocketPort;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.infrastructure.config.ApplicationProperties;
import com.recurrentsolution.trading.runtime.event.SessionActivatedEvent;
import com.recurrentsolution.trading.runtime.registry.TokenSubscriptionRegistry;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * BenchmarkIndexService — always-on index subscriptions (NIFTY, SENSEX, VIX, etc.).
 */
@Component
public class BenchmarkIndexService {

    private static final Logger log = LoggerFactory.getLogger(BenchmarkIndexService.class);

    private final ApplicationProperties properties;
    private final KiteTickWebSocketPort webSocketPort;
    private final TokenSubscriptionRegistry subscriptionRegistry;

    private Set<Instrument> benchmarkInstruments = Set.of();
    private List<BenchmarkEntry> benchmarkEntries = List.of();
    private volatile boolean instrumentsRegistered;

    public record BenchmarkEntry(String label, Instrument instrument) {}

    public BenchmarkIndexService(
            ApplicationProperties properties,
            @Lazy KiteTickWebSocketPort webSocketPort,
            @Lazy TokenSubscriptionRegistry subscriptionRegistry) {
        this.properties = properties;
        this.webSocketPort = webSocketPort;
        this.subscriptionRegistry = subscriptionRegistry;
    }

    @PostConstruct
    void loadFromConfig() {
        List<ApplicationProperties.BenchmarkIndexProperties> configured =
                properties.benchmarkIndices() != null ? properties.benchmarkIndices() : List.of();

        Set<Instrument> loaded = new LinkedHashSet<>();
        List<BenchmarkEntry> entries = new java.util.ArrayList<>();
        for (ApplicationProperties.BenchmarkIndexProperties entry : configured) {
            Instrument instrument = Instrument.of(
                    entry.token(),
                    entry.tradingSymbol(),
                    entry.exchange()
            );
            loaded.add(instrument);
            entries.add(new BenchmarkEntry(entry.label(), instrument));
        }
        benchmarkInstruments = Collections.unmodifiableSet(loaded);
        benchmarkEntries = List.copyOf(entries);
        log.info("BenchmarkIndexService: configured {} benchmark index(es)", benchmarkInstruments.size());
    }

    private void ensureInstrumentsRegistered() {
        if (instrumentsRegistered) {
            return;
        }
        synchronized (this) {
            if (instrumentsRegistered) {
                return;
            }
            for (Instrument instrument : benchmarkInstruments) {
                webSocketPort.registerInstrument(instrument);
                log.info("BenchmarkIndexService: registered instrument for ticks {}", instrument);
            }
            instrumentsRegistered = true;
        }
    }

    public List<BenchmarkEntry> getBenchmarkEntries() {
        return benchmarkEntries;
    }

    public Set<Instrument> getBenchmarkInstruments() {
        return benchmarkInstruments;
    }

    public Set<Long> getBenchmarkTokens() {
        return benchmarkInstruments.stream()
                .map(Instrument::token)
                .collect(Collectors.toUnmodifiableSet());
    }

    @EventListener
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public void onSessionActivated(SessionActivatedEvent event) {
        ensureInstrumentsRegistered();
        log.info("BenchmarkIndexService: session activated for userId={} — refreshing subscriptions",
                event.platformUserId());
        subscriptionRegistry.refreshSubscriptions();
    }
}
