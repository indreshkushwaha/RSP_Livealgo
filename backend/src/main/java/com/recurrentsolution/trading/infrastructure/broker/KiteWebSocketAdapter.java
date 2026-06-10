package com.recurrentsolution.trading.infrastructure.broker;

import com.recurrentsolution.trading.application.port.KiteTickWebSocketPort;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.common.Quote;
import com.recurrentsolution.trading.runtime.market.QuoteCache;
import com.recurrentsolution.trading.runtime.market.TickDispatcher;
import com.zerodhatech.kiteconnect.kitehttp.exceptions.KiteException;
import com.zerodhatech.models.Depth;
import com.zerodhatech.models.Tick;
import com.zerodhatech.ticker.KiteTicker;
import com.zerodhatech.ticker.OnConnect;
import com.zerodhatech.ticker.OnDisconnect;
import com.zerodhatech.ticker.OnError;
import com.zerodhatech.ticker.OnOrderUpdate;
import com.zerodhatech.ticker.OnTicks;
import com.recurrentsolution.trading.runtime.event.OrderUpdateEvent;
import com.recurrentsolution.trading.runtime.event.SessionActivatedEvent;
import com.recurrentsolution.trading.runtime.event.SessionExpiredEvent;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * KiteWebSocketAdapter — infrastructure implementation of {@link KiteTickWebSocketPort}.
 *
 * <h2>Responsibility</h2>
 * <p>Wraps Zerodha's {@link KiteTicker} to provide a clean, domain-oriented API for:</p>
 * <ul>
 *   <li>Establishing and maintaining the WebSocket connection to {@code wss://ws.kite.trade}</li>
 *   <li>Subscribing / unsubscribing instrument tokens</li>
 *   <li>Converting raw Kite {@link Tick} objects (binary, broker-specific) into domain
 *       {@link Quote} value objects (pure, framework-agnostic)</li>
 *   <li>Forwarding converted quotes to {@link TickDispatcher}</li>
 * </ul>
 *
 * <h2>Connection lifecycle</h2>
 * <pre>
 *   BrokerLoginUseCase.persistSession()
 *       → ApplicationEventPublisher.publishEvent(SessionActivatedEvent)
 *       → KiteWebSocketAdapter.connect(accessToken)
 *       → KiteTicker.connect()
 *       → OnConnect.onConnected() callback
 *       → KiteTicker.subscribe(desiredTokens)
 *       → Ticks arrive → OnTicks.onTicks() → TickDispatcher.dispatch()
 * </pre>
 *
 * <h2>Reconnection</h2>
 * {@link KiteTicker#setTryReconnection(boolean)} enables automatic reconnection.
 * The SDK handles exponential back-off internally.
 *
 * <h2>Subscription delta management</h2>
 * {@link #updateSubscriptions(Set)} stores the desired token set. If connected,
 * it calls subscribe immediately. If not yet connected, the set is applied in the
 * {@code onConnected} callback.
 *
 * <h2>Tick mode</h2>
 * All tokens are subscribed in {@code quote} mode — LTP + top-of-book bid/ask + volume.
 * This provides the data required for spread mid-price calculations.
 *
 * <h2>Instrument lookup</h2>
 * Kite ticks carry only a numeric token. {@link #registerInstrument(Instrument)} must be
 * called before any tick for that instrument can be converted to a domain {@link Quote}.
 * This is called by the application layer when runs register their instruments.
 *
 * <h2>Architecture note</h2>
 * Infrastructure layer — the ONLY class that imports {@code com.zerodhatech.*}.
 * Application and domain layers are completely isolated from the Kite SDK.
 */
@Component
public class KiteWebSocketAdapter implements KiteTickWebSocketPort {

    private static final Logger log = LoggerFactory.getLogger(KiteWebSocketAdapter.class);

    private final TickDispatcher           tickDispatcher;
    private final QuoteCache               quoteCache;
    private final ApplicationEventPublisher eventPublisher;

    /** Lazily created; replaced on each call to connect(). */
    private volatile KiteTicker ticker;

    /** True when the WebSocket handshake has completed and the connection is healthy. */
    private final AtomicBoolean connected = new AtomicBoolean(false);

    /**
     * The complete desired token set. Stored so that pending subscriptions can be
     * applied in the onConnected callback when connect() is called after updateSubscriptions().
     */
    private final AtomicReference<Set<Long>> desiredTokens =
            new AtomicReference<>(Collections.emptySet());

    /**
     * Token → Instrument mapping. Required to construct domain {@link Quote} objects
     * from raw ticks that carry only the integer token.
     * Populated via {@link #registerInstrument(Instrument)}.
     */
    private final Map<Long, Instrument> tokenInstrumentMap = new ConcurrentHashMap<>();

    public KiteWebSocketAdapter(
            TickDispatcher tickDispatcher,
            QuoteCache quoteCache,
            ApplicationEventPublisher eventPublisher) {
        this.tickDispatcher = tickDispatcher;
        this.quoteCache     = quoteCache;
        this.eventPublisher = eventPublisher;
    }

    // ── Spring event listeners ────────────────────────────────────────────────

    /**
     * React to a successful broker login by connecting the Kite tick feed.
     *
     * <p>Published by {@code BrokerLoginUseCase.login()} after the session is persisted
     * to the database. Calling {@link #connect(String)} here decouples the use case
     * from the WebSocket infrastructure — the use case only knows about the event.</p>
     *
     * @param event  the activation event carrying the new access token
     */
    @EventListener
    public void onSessionActivated(SessionActivatedEvent event) {
        log.info("KiteWebSocketAdapter: SessionActivatedEvent received for platformUserId={} brokerAccountId={} — connecting tick feed",
                event.platformUserId(), event.brokerAccountId());
        connect(event.accessToken(), event.apiKey());
    }

    /**
     * React to a session expiry or invalidation by disconnecting the tick feed and
     * clearing stale quote data.
     *
     * @param event  the expiry event carrying the reason
     */
    @EventListener
    public void onSessionExpired(SessionExpiredEvent event) {
        log.warn("KiteWebSocketAdapter: SessionExpiredEvent received (reason={}) — disconnecting tick feed",
                event.reason());
        disconnect();
        quoteCache.clear();
    }

    // ── KiteTickWebSocketPort ────────────────────────────────────────────────

    @Override
    public void connect(String accessToken, String apiKey) {
        if (connected.get()) {
            log.warn("KiteWebSocketAdapter.connect(): already connected — ignoring duplicate call");
            return;
        }

        // Drop any stale ticker left from a prior disconnect/reconnect cycle before opening
        // a new connection — avoids duplicate KiteTicker instances fighting for the session.
        if (this.ticker != null) {
            log.info("KiteWebSocketAdapter: tearing down stale ticker before reconnect");
            disconnect();
        }

        log.info("KiteWebSocketAdapter: connecting to Kite tick feed (apiKey prefix={})",
                safePrefix(apiKey));

        KiteTicker newTicker = new KiteTicker(accessToken, apiKey);
        newTicker.setTryReconnection(true);
        try {
            newTicker.setMaximumRetries(10);
            newTicker.setMaximumRetryInterval(30);
        } catch (KiteException e) {
            log.warn("KiteWebSocketAdapter: could not configure reconnection params — {}", e.getMessage());
        }

        newTicker.setOnConnectedListener(new OnConnect() {
            @Override
            public void onConnected() {
                log.info("KiteWebSocketAdapter: WebSocket connected to Kite tick feed");
                connected.set(true);
                // Apply any subscriptions that were requested before connect() completed.
                Set<Long> pending = desiredTokens.get();
                if (!pending.isEmpty()) {
                    log.info("KiteWebSocketAdapter: applying {} pending subscription(s) on connect",
                            pending.size());
                    applySubscriptions(KiteWebSocketAdapter.this.ticker, pending);
                }
            }
        });

        newTicker.setOnDisconnectedListener(new OnDisconnect() {
            @Override
            public void onDisconnected() {
                log.warn("KiteWebSocketAdapter: WebSocket disconnected — reconnection will be attempted");
                connected.set(false);
            }
        });

        newTicker.setOnErrorListener(new OnError() {
            @Override
            public void onError(Exception e) {
                log.error("KiteWebSocketAdapter: WebSocket exception — {}", e.getMessage(), e);
            }

            @Override
            public void onError(KiteException e) {
                log.error("KiteWebSocketAdapter: Kite API error [code={}] — {}", e.code, e.getMessage());
            }

            @Override
            public void onError(String error) {
                log.error("KiteWebSocketAdapter: WebSocket error — {}", error);
            }
        });

        newTicker.setOnTickerArrivalListener(new OnTicks() {
            @Override
            public void onTicks(ArrayList<Tick> ticks) {
                if (ticks == null || ticks.isEmpty()) return;
                for (Tick tick : ticks) {
                    try {
                        Quote quote = convertTick(tick);
                        if (quote != null) {
                            tickDispatcher.dispatch(quote);
                        }
                    } catch (Exception e) {
                        log.error("KiteWebSocketAdapter: tick conversion failed for token [{}]: {}",
                                tick.getInstrumentToken(), e.getMessage(), e);
                    }
                }
            }
        });

        newTicker.setOnOrderUpdateListener(new OnOrderUpdate() {
            @Override
            public void onOrderUpdate(com.zerodhatech.models.Order order) {
                if (order == null || order.orderId == null) return;
                try {
                    log.info("KiteWebSocketAdapter: order update received orderId=[{}] status=[{}] symbol=[{}]",
                            order.orderId, order.status, order.tradingSymbol);

                    int filledQty = parseIntSafe(order.filledQuantity);
                    eventPublisher.publishEvent(new OrderUpdateEvent(
                            order.orderId,
                            order.status,
                            filledQty,
                            order.averagePrice,
                            order.statusMessage,
                            order.tradingSymbol,
                            Instant.now(),
                            order.tag
                    ));
                } catch (Exception e) {
                    log.error("KiteWebSocketAdapter: failed to publish OrderUpdateEvent for orderId=[{}]: {}",
                            order.orderId, e.getMessage(), e);
                }
            }
        });

        this.ticker = newTicker;
        newTicker.connect();
    }

    @Override
    public void disconnect() {
        KiteTicker t = this.ticker;
        if (t != null) {
            log.info("KiteWebSocketAdapter: disconnecting from Kite tick feed");
            connected.set(false);
            try {
                t.disconnect();
            } catch (Exception e) {
                log.warn("KiteWebSocketAdapter: error during disconnect — {}", e.getMessage());
            }
            this.ticker = null;
        }
    }

    @Override
    public void updateSubscriptions(Set<Long> instrumentTokens) {
        Set<Long> immutable = Collections.unmodifiableSet(new java.util.HashSet<>(instrumentTokens));
        desiredTokens.set(immutable);
        log.debug("KiteWebSocketAdapter: desired token set updated ({} tokens)", instrumentTokens.size());

        KiteTicker t = this.ticker;
        if (t == null || !connected.get()) {
            log.debug("KiteWebSocketAdapter: not connected — subscriptions will be applied on next connect");
            return;
        }
        applySubscriptions(t, immutable);
    }

    @Override
    public boolean isConnected() {
        KiteTicker t = this.ticker;
        return t != null && connected.get() && t.isConnectionOpen();
    }

    // ── Instrument registration ──────────────────────────────────────────────

    /**
     * Register an instrument so its ticks can be converted to domain {@link Quote} objects.
     * Must be called before any tick for this instrument will be processed.
     *
     * @param instrument  the instrument to register
     */
    @Override
    public void registerInstrument(Instrument instrument) {
        tokenInstrumentMap.put(instrument.token(), instrument);
        log.debug("KiteWebSocketAdapter: registered instrument {} (token={})",
                instrument.tradingSymbol(), instrument.token());
    }

    /**
     * Deregister an instrument. Called when all active runs using this instrument are complete.
     *
     * @param token  the instrument token to remove from the lookup map
     */
    @Override
    public void deregisterInstrument(long token) {
        Instrument removed = tokenInstrumentMap.remove(token);
        if (removed != null) {
            log.debug("KiteWebSocketAdapter: deregistered instrument {} (token={})",
                    removed.tradingSymbol(), token);
        }
    }

    // ── Tick conversion ──────────────────────────────────────────────────────

    /**
     * Convert a Kite {@link Tick} (broker-specific, mutable) to a domain {@link Quote}
     * (pure, immutable value object).
     *
     * <p>Returns {@code null} if the token is not registered — this can happen transiently
     * if a tick arrives before the instrument is registered. The tick is silently dropped;
     * the next tick for the same instrument will be processed normally.</p>
     */
    private Quote convertTick(Tick tick) {
        long token = tick.getInstrumentToken();
        Instrument instrument = tokenInstrumentMap.get(token);

        if (instrument == null) {
            log.trace("KiteWebSocketAdapter: unregistered token [{}] — ignoring tick", token);
            return null;
        }

        Money ltp    = toMoney(tick.getLastTradedPrice());
        long  volume = (long) tick.getVolumeTradedToday();

        // Extract top-of-book bid and ask from market depth.
        // getMarketDepth() returns Map<"buy"|"sell", ArrayList<Depth>>.
        Map<String, ArrayList<Depth>> depth = tick.getMarketDepth();
        Money bid = Money.ZERO;
        Money ask = Money.ZERO;

        if (depth != null) {
            List<Depth> buyDepth  = depth.get("buy");
            List<Depth> sellDepth = depth.get("sell");
            if (buyDepth  != null && !buyDepth.isEmpty())  bid = toMoney(buyDepth.get(0).getPrice());
            if (sellDepth != null && !sellDepth.isEmpty()) ask = toMoney(sellDepth.get(0).getPrice());
        }

        if (bid.isZero() || ask.isZero()) {
            // LTP-only mode — no spread data available (indices, circuit-hit, pre-market)
            return Quote.ltpOnly(instrument, ltp, Instant.now());
        }

        return Quote.of(instrument, ltp, bid, ask, volume, Instant.now());
    }

    // ── Subscription helpers ─────────────────────────────────────────────────

    /**
     * Subscribe the given token set in QUOTE mode on the active ticker.
     *
     * @param t      the active KiteTicker (must not be null)
     * @param tokens the tokens to subscribe
     */
    private void applySubscriptions(KiteTicker t, Set<Long> tokens) {
        if (tokens.isEmpty()) return;
        ArrayList<Long> tokenList = new ArrayList<>(tokens);
        log.info("KiteWebSocketAdapter: subscribing {} token(s) in QUOTE mode", tokenList.size());
        t.subscribe(tokenList);
        t.setMode(tokenList, KiteTicker.modeQuote);
    }

    // ── Utilities ────────────────────────────────────────────────────────────

    private static Money toMoney(double value) {
        return Money.of(BigDecimal.valueOf(value));
    }

    private static String safePrefix(String s) {
        if (s == null || s.length() < 4) return "***";
        return s.substring(0, 4) + "***";
    }

    private static int parseIntSafe(String s) {
        if (s == null || s.isBlank()) return 0;
        try { return Integer.parseInt(s.strip()); }
        catch (NumberFormatException e) { return 0; }
    }

    @PreDestroy
    public void onShutdown() {
        log.info("KiteWebSocketAdapter: application shutdown — closing WebSocket connection");
        disconnect();
    }
}
