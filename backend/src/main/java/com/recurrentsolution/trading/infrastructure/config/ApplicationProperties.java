package com.recurrentsolution.trading.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Type-safe configuration binding for the {@code app.trading.*} namespace.
 */
@ConfigurationProperties(prefix = "app.trading")
public record ApplicationProperties(
        WebSocketProperties websocket,
        ReconciliationProperties reconciliation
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
}
