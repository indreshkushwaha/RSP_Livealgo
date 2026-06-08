package com.recurrentsolution.trading.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * JWT authentication configuration ({@code app.auth.*}).
 */
@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(
        String jwtSecret,
        long jwtExpiryHours
) {
    public Duration jwtExpiry() {
        return Duration.ofHours(jwtExpiryHours);
    }
}
