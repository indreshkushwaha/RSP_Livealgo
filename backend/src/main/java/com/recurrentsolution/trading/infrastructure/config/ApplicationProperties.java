package com.recurrentsolution.trading.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Type-safe configuration binding for the {@code app.trading.*} namespace.
 *
 * <h2>How it works</h2>
 * Spring Boot binds {@code application.yml} values starting with {@code app.trading}
 * into this record at startup. The {@code @ConfigurationPropertiesScan} in
 * {@link com.recurrentsolution.trading.bootstrap.TradingPlatformApplication}
 * registers this bean automatically.
 *
 * <h2>Why records?</h2>
 * Records are immutable by construction — config must not be mutated at runtime.
 * Records also give us concise syntax without Lombok, keeping infrastructure config
 * readable without annotation processing side effects.
 *
 * <h2>Usage</h2>
 * <pre>
 *   {@code @Autowired ApplicationProperties props;}
 *   {@code long interval = props.websocket().snapshotIntervalMs();}
 * </pre>
 *
 * <h2>Corresponding YAML</h2>
 * <pre>
 *   app:
 *     trading:
 *       websocket:
 *         snapshot-interval-ms: 500
 *       reconciliation:
 *         interval-ms: 60000
 *       broker:
 *         api-key: ...
 *         api-secret: ...
 * </pre>
 */
@ConfigurationProperties(prefix = "app.trading")
public record ApplicationProperties(
        WebSocketProperties websocket,
        ReconciliationProperties reconciliation,
        BrokerProperties broker
) {

    /** WebSocket broadcast configuration. */
    public record WebSocketProperties(
            /**
             * Interval in milliseconds at which snapshot data is pushed to clients.
             * Default: 500ms. Never push every tick — snapshot at this interval only.
             */
            long snapshotIntervalMs
    ) {
        public Duration snapshotInterval() {
            return Duration.ofMillis(snapshotIntervalMs);
        }
    }

    /** Reconciliation job configuration. */
    public record ReconciliationProperties(
            /**
             * Interval in milliseconds between periodic reconciliation runs.
             * Default: 60000 (60 seconds).
             */
            long intervalMs
    ) {
        public Duration interval() {
            return Duration.ofMillis(intervalMs);
        }
    }

    /** Broker API credentials — injected from environment variables, never from YAML directly. */
    public record BrokerProperties(
            String apiKey,
            String apiSecret
    ) {}
}
