package com.recurrentsolution.trading.application.port;

import com.recurrentsolution.trading.domain.common.Instrument;

import java.util.Set;

/**
 * KiteTickWebSocketPort — application port for managing the Kite tick data WebSocket connection.
 *
 * <h2>Responsibility</h2>
 * <p>This port is the single control surface for the persistent WebSocket connection to Kite's
 * tick data feed ({@code wss://ws.kite.trade}). It allows the application layer to:</p>
 * <ol>
 *   <li>Connect / disconnect the feed using the active broker session's access token</li>
 *   <li>Subscribe to instrument tokens so ticks start flowing</li>
 *   <li>Unsubscribe tokens when no active run needs them (to reduce data volume)</li>
 *   <li>Query connection state</li>
 * </ol>
 *
 * <h2>Who calls this port?</h2>
 * <ul>
 *   <li>{@code TokenSubscriptionRegistry} — when a run registers or unregisters its instruments,
 *       the registry recomputes the required token set and calls {@link #updateSubscriptions(Set)}.</li>
 *   <li>{@code BrokerLoginUseCase} — after a successful session is persisted, calls
 *       {@link #connect(String)} to activate the tick feed.</li>
 *   <li>{@code SessionExpiryWatcher} (Phase 13) — calls {@link #disconnect()} when the
 *       session expires or is invalidated.</li>
 * </ul>
 *
 * <h2>Where do ticks go?</h2>
 * The implementation ({@code KiteWebSocketAdapter}) is responsible for converting raw Kite binary
 * ticks into domain {@link com.recurrentsolution.trading.domain.common.Quote} objects and forwarding
 * them to {@link com.recurrentsolution.trading.runtime.market.TickDispatcher}. The application
 * layer port does not expose a callback — that is wired at the infrastructure level.
 *
 * <h2>Thread safety contract</h2>
 * <p>All methods on this port MUST be safe to call from any thread. The Kite WebSocket
 * client fires callbacks on its own internal thread pool. {@link #connect(String)} and
 * {@link #updateSubscriptions(Set)} may also be called from the Spring event thread.</p>
 *
 * <h2>Tick modes</h2>
 * <p>Kite supports three subscription modes:</p>
 * <ul>
 *   <li>{@code ltp} — last traded price only (6 bytes per tick)</li>
 *   <li>{@code quote} — LTP + bid/ask/volume (44 bytes per tick, used by this platform)</li>
 *   <li>{@code full} — all depth levels (184 bytes per tick, overkill for our use case)</li>
 * </ul>
 * The implementation subscribes in {@code quote} mode, which provides the bid/ask spread data
 * required for mid-price calculations in the strategy layer.
 *
 * <h2>Architecture note</h2>
 * Application layer port — the implementation ({@code KiteWebSocketAdapter}) lives in
 * {@code infrastructure.broker}.
 */
public interface KiteTickWebSocketPort {

    /**
     * Establish the WebSocket connection to Kite's tick data feed.
     *
     * @param accessToken  the Kite access token from the active broker session
     * @param apiKey       the user's Kite API key (required for WebSocket handshake)
     */
    void connect(String accessToken, String apiKey);

    /**
     * Gracefully close the WebSocket connection.
     *
     * <p>Called when the broker session expires or the application is shutting down.
     * After this call, no further ticks will be dispatched. Calling {@link #connect(String)}
     * again after this is safe.</p>
     */
    void disconnect();

    /**
     * Replace the full set of subscribed instrument tokens.
     *
     * <p>The implementation MUST compute the delta between the current subscription and the
     * new set, calling unsubscribe on removed tokens and subscribe on added tokens. This
     * minimises unnecessary churn on the Kite WS session.</p>
     *
     * <p>If the connection is not active, the implementation must record the desired token set
     * internally so it can apply the subscriptions immediately upon the next successful
     * {@link #connect(String)} call.</p>
     *
     * @param instrumentTokens  complete set of tokens that should be subscribed (may be empty)
     */
    void updateSubscriptions(Set<Long> instrumentTokens);

    /**
     * Returns {@code true} if the WebSocket connection is currently established and healthy.
     */
    boolean isConnected();

    /**
     * Register an instrument so incoming ticks for its token can be converted to domain quotes.
     */
    void registerInstrument(Instrument instrument);

    /**
     * Remove a token from the instrument lookup map.
     */
    void deregisterInstrument(long token);
}
