package com.recurrentsolution.trading.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * Type-safe configuration binding for the {@code app.trading.*} namespace.
 */
@ConfigurationProperties(prefix = "app.trading")
public record ApplicationProperties(
        WebSocketProperties websocket,
        ReconciliationProperties reconciliation,
        List<BenchmarkIndexProperties> benchmarkIndices
) {

    /** WebSocket broadcast configuration. */
    public record WebSocketProperties(
            long snapshotIntervalMs
    ) {
        public Duration snapshotInterval() {
            return Duration.ofMillis(snapshotIntervalMs);
        }
    }

    /** Reconciliation job configuration. */
    public record ReconciliationProperties(
            long intervalMs
    ) {
        public Duration interval() {
            return Duration.ofMillis(intervalMs);
        }
    }

    /** Always-on benchmark index subscription (NIFTY, SENSEX, VIX, etc.). */
    public record BenchmarkIndexProperties(
            String label,
            String tradingSymbol,
            String exchange,
            long token
    ) {}
}
