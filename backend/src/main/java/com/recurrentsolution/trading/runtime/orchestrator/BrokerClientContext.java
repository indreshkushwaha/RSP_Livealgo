package com.recurrentsolution.trading.runtime.orchestrator;

import com.zerodhatech.kiteconnect.KiteConnect;

import java.time.Instant;

/**
 * In-memory context for an authenticated user's Kite REST client.
 *
 * <p>{@link KiteConnect} is stored here so execution adapters can obtain a ready-to-use
 * client without re-reading credentials from the database on every order.</p>
 */
public record BrokerClientContext(
        String      userId,
        String      brokerAccountId,
        KiteConnect kiteConnect,
        Instant     expiryTime
) {

    public boolean isExpired() {
        return Instant.now().isAfter(expiryTime);
    }

    public boolean isUsable() {
        return !isExpired();
    }
}
