package com.recurrentsolution.trading.runtime.event;

import java.time.Instant;

/**
 * SessionExpiredEvent — fired when the active broker session expires or is invalidated.
 *
 * <h2>When this event is published</h2>
 * <ul>
 *   <li><strong>Automatic expiry</strong>: Kite sessions expire at 06:00 IST the next morning.
 *       A scheduled {@code SessionExpiryWatcher} (Phase 13) polls the active session's
 *       {@code tokenExpiry} and publishes this event when it passes.</li>
 *   <li><strong>Kite session hook</strong>: {@code KiteConnect.sessionExpiryHook} is invoked
 *       by the SDK when a REST API call returns HTTP 403 (TokenException). The hook
 *       implementation publishes this event.</li>
 *   <li><strong>Manual logout</strong>: if a future logout endpoint is added, it publishes
 *       this event before deleting the session record.</li>
 * </ul>
 *
 * <h2>Listeners</h2>
 * <ul>
 *   <li>{@code KiteWebSocketAdapter} — calls {@code disconnect()} to close the tick feed</li>
 *   <li>{@code QuoteCache} — clears stale prices so the next session starts clean</li>
 *   <li>{@code TokenSubscriptionRegistry} — any logged warnings about active runs without
 *       a live session are helpful for incident response</li>
 * </ul>
 *
 * <h2>Architecture note</h2>
 * Runtime layer — pure data carrier, no framework imports.
 *
 * @param reason       human-readable explanation (e.g. "token_expired", "manual_logout")
 * @param expiredAt    when the expiry was detected
 */
public record SessionExpiredEvent(
        String  reason,
        Instant expiredAt
) {}
