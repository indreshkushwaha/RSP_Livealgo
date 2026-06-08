package com.recurrentsolution.trading.runtime.event;

import java.time.Instant;

/**
 * SessionActivatedEvent — fired when a broker session becomes active and usable.
 *
 * @param platformUserId  platform user identifier (X-User-Id)
 * @param accessToken     Kite access token for WebSocket connection
 * @param apiKey          user's Kite API key (required for WebSocket handshake)
 * @param brokerAccountId Kite user ID (e.g. "ZE1234")
 * @param activatedAt     when the session was created
 */
public record SessionActivatedEvent(
        String  platformUserId,
        String  accessToken,
        String  apiKey,
        String  brokerAccountId,
        Instant activatedAt
) {}
