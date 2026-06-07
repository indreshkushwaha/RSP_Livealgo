package com.recurrentsolution.trading.infrastructure.broker;

import com.recurrentsolution.trading.application.port.BrokerClient;
import com.recurrentsolution.trading.application.port.BrokerSessionRepository;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.order.OrderType;
import com.recurrentsolution.trading.domain.order.ProductType;
import com.recurrentsolution.trading.domain.session.BrokerSession;
import com.recurrentsolution.trading.infrastructure.config.ApplicationProperties;
import com.recurrentsolution.trading.shared.exception.BrokerException;
import com.zerodhatech.kiteconnect.KiteConnect;
import com.zerodhatech.kiteconnect.kitehttp.exceptions.KiteException;
import com.zerodhatech.models.Depth;
import com.zerodhatech.models.MarketDepth;
import com.zerodhatech.models.Order;
import com.zerodhatech.models.OrderParams;
import com.zerodhatech.models.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * KiteBrokerClient — infrastructure implementation of {@link BrokerClient}.
 *
 * <h2>Responsibility</h2>
 * <p>Wraps Zerodha's {@link KiteConnect} REST client to implement all real-money and
 * data operations defined by the {@link BrokerClient} port:</p>
 * <ul>
 *   <li>{@link #placeOrder} — route an order to the exchange via Kite REST API</li>
 *   <li>{@link #cancelOrder} — cancel a pending order</li>
 *   <li>{@link #fetchOrderStatus} — poll order fill status (used by reconciliation)</li>
 *   <li>{@link #fetchQuotes} — fetch current market quotes for instruments</li>
 *   <li>{@link #generateSession} — exchange OAuth request_token for access_token</li>
 * </ul>
 *
 * <h2>Thread safety — KiteConnect is NOT thread-safe</h2>
 * <p>The Kite Java SDK's {@link KiteConnect} instance holds state (access token, public token).
 * The SDK does not synchronise access. Creating a single shared instance and calling it from
 * multiple threads would result in race conditions on the token fields.</p>
 *
 * <p><strong>Solution: construct a new {@link KiteConnect} instance per call.</strong>
 * Each method call reads the active session from the {@code BrokerSessionRepository},
 * constructs a fresh {@link KiteConnect} with the current access token, makes the API call,
 * and discards the instance. This is safe because {@link KiteConnect} is a thin HTTP wrapper —
 * construction cost is negligible (no connection pool, no background threads).</p>
 *
 * <h2>Session availability</h2>
 * <p>Every method that calls the broker REST API (i.e., everything except {@link #generateSession})
 * requires an active session. If no active session exists, a {@link BrokerException} is thrown.
 * This surfaces as an HTTP 502 response to the caller, signalling that the backend cannot
 * reach the upstream broker.</p>
 *
 * <h2>Exception handling</h2>
 * <p>The Kite SDK throws three types of checked exceptions: {@link KiteException}
 * (broker application error), {@link IOException} (network error), and
 * {@code JSONException} (response parsing error). All three are caught and wrapped
 * in {@link BrokerException} with appropriate context. Network failures set
 * {@code networkFailure = true} to trigger crash-safe reconciliation.</p>
 *
 * <h2>Order variety</h2>
 * <p>Kite requires an "order variety" parameter for all order placement and cancellation
 * calls. This platform uses {@code "regular"} for all orders (as opposed to AMO,
 * CO, or BO order types which are not needed for intraday straddle strategies).</p>
 *
 * <h2>Architecture note</h2>
 * Infrastructure layer — the only class (besides {@link KiteWebSocketAdapter}) that
 * imports {@code com.zerodhatech.*}. Application and domain layers are fully isolated.
 */
@Component
public class KiteBrokerClient implements BrokerClient {

    private static final Logger log = LoggerFactory.getLogger(KiteBrokerClient.class);

    /** Kite order variety used for all orders — "regular" = exchange-routed standard order. */
    private static final String ORDER_VARIETY = "regular";

    private final ApplicationProperties       appProperties;
    private final BrokerSessionRepository     sessionRepository;
    private final ApplicationEventPublisher   eventPublisher;

    public KiteBrokerClient(
            ApplicationProperties appProperties,
            BrokerSessionRepository sessionRepository,
            ApplicationEventPublisher eventPublisher) {
        this.appProperties     = appProperties;
        this.sessionRepository = sessionRepository;
        this.eventPublisher    = eventPublisher;
    }

    // ── BrokerClient implementation ──────────────────────────────────────────

    @Override
    public String placeOrder(OrderRequest request) {
        KiteConnect kite = kiteWithActiveSession();
        log.info("KiteBrokerClient.placeOrder: {} {} {} qty={} tag={}",
                request.isBuy() ? "BUY" : "SELL",
                request.instrument().tradingSymbol(),
                request.orderType(),
                request.quantity(),
                request.clientTag());

        OrderParams params = toOrderParams(request);
        try {
            Order order = kite.placeOrder(params, ORDER_VARIETY);
            log.info("KiteBrokerClient.placeOrder: success brokerOrderId={}", order.orderId);
            return order.orderId;
        } catch (KiteException e) {
            throw new BrokerException(
                "Order placement rejected by Kite [code=" + e.code + "]: " + e.message,
                e, false);
        } catch (IOException e) {
            throw new BrokerException(
                "Network error placing order for " + request.instrument().tradingSymbol(),
                e, true);
        } catch (Exception e) {
            throw new BrokerException(
                "Unexpected error placing order: " + e.getMessage(),
                e, false);
        }
    }

    @Override
    public void cancelOrder(String brokerOrderId) {
        KiteConnect kite = kiteWithActiveSession();
        log.info("KiteBrokerClient.cancelOrder: brokerOrderId={}", brokerOrderId);

        try {
            kite.cancelOrder(brokerOrderId, ORDER_VARIETY);
            log.info("KiteBrokerClient.cancelOrder: success brokerOrderId={}", brokerOrderId);
        } catch (KiteException e) {
            throw new BrokerException(
                "Cancel order rejected by Kite [code=" + e.code + "] orderId=" + brokerOrderId + ": " + e.message,
                e, false);
        } catch (IOException e) {
            throw new BrokerException(
                "Network error cancelling order " + brokerOrderId,
                e, true);
        } catch (Exception e) {
            throw new BrokerException(
                "Unexpected error cancelling order " + brokerOrderId + ": " + e.getMessage(),
                e, false);
        }
    }

    @Override
    public OrderStatusResponse fetchOrderStatus(String brokerOrderId) {
        KiteConnect kite = kiteWithActiveSession();
        log.debug("KiteBrokerClient.fetchOrderStatus: brokerOrderId={}", brokerOrderId);

        try {
            List<Order> orders = kite.getOrders();
            Order order = orders.stream()
                .filter(o -> brokerOrderId.equals(o.orderId))
                .findFirst()
                .orElseThrow(() -> new BrokerException(
                    "Order not found at broker: " + brokerOrderId));

            return toOrderStatusResponse(order);
        } catch (BrokerException e) {
            throw e;
        } catch (KiteException e) {
            throw new BrokerException(
                "Kite error fetching order status [code=" + e.code + "] orderId=" + brokerOrderId + ": " + e.message,
                e, false);
        } catch (IOException e) {
            throw new BrokerException(
                "Network error fetching order status for " + brokerOrderId,
                e, true);
        } catch (Exception e) {
            throw new BrokerException(
                "Unexpected error fetching order status: " + e.getMessage(),
                e, false);
        }
    }

    @Override
    public List<QuoteResponse> fetchQuotes(List<Instrument> instruments) {
        KiteConnect kite = kiteWithActiveSession();
        // Kite's quote API requires "EXCHANGE:SYMBOL" format strings
        String[] quoteKeys = instruments.stream()
            .map(i -> i.exchange() + ":" + i.tradingSymbol())
            .toArray(String[]::new);

        log.debug("KiteBrokerClient.fetchQuotes: {} instrument(s)", instruments.size());

        try {
            Map<String, com.zerodhatech.models.Quote> rawQuotes = kite.getQuote(quoteKeys);
            List<QuoteResponse> result = new ArrayList<>(instruments.size());

            for (Instrument instrument : instruments) {
                String key = instrument.exchange() + ":" + instrument.tradingSymbol();
                com.zerodhatech.models.Quote raw = rawQuotes.get(key);

                if (raw == null) {
                    log.warn("KiteBrokerClient.fetchQuotes: no quote returned for {}", key);
                    continue;
                }

                Money ltp = toMoney(raw.lastPrice);
                Money bid = Money.ZERO;
                Money ask = Money.ZERO;

                if (raw.depth != null) {
                    List<Depth> buyDepth  = raw.depth.buy;
                    List<Depth> sellDepth = raw.depth.sell;
                    if (buyDepth  != null && !buyDepth.isEmpty())  bid = toMoney(buyDepth.get(0).getPrice());
                    if (sellDepth != null && !sellDepth.isEmpty()) ask = toMoney(sellDepth.get(0).getPrice());
                }

                result.add(new QuoteResponse(instrument, ltp, bid, ask));
            }

            return result;
        } catch (BrokerException e) {
            throw e;
        } catch (KiteException e) {
            throw new BrokerException(
                "Kite error fetching quotes [code=" + e.code + "]: " + e.message,
                e, false);
        } catch (IOException e) {
            throw new BrokerException(
                "Network error fetching quotes",
                e, true);
        } catch (Exception e) {
            throw new BrokerException(
                "Unexpected error fetching quotes: " + e.getMessage(),
                e, false);
        }
    }

    @Override
    public SessionCredentials generateSession(String apiKey, String requestToken) {
        // generateSession does NOT require an existing active session —
        // it IS the call that creates the session.
        log.info("KiteBrokerClient.generateSession: apiKey prefix={}", safePrefix(apiKey));

        String apiSecret = appProperties.broker().apiSecret();
        KiteConnect kite = new KiteConnect(apiKey);

        try {
            User user = kite.generateSession(requestToken, apiSecret);

            // Token expiry is always 06:00 IST the next morning.
            // The SDK's User model does not return expiry — we compute it.
            Instant expiry = computeTokenExpiry();

            log.info("KiteBrokerClient.generateSession: session created for userId={}", user.userId);

            return new SessionCredentials(
                user.accessToken,
                user.publicToken,
                user.userId,
                user.userName,
                expiry
            );
        } catch (KiteException e) {
            throw new BrokerException(
                "Kite rejected session generation [code=" + e.code + "]: " + e.message,
                e, false);
        } catch (IOException e) {
            throw new BrokerException(
                "Network error during session generation",
                e, true);
        } catch (Exception e) {
            throw new BrokerException(
                "Unexpected error generating session: " + e.getMessage(),
                e, false);
        }
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    /**
     * Retrieve the active broker session and construct a thread-local {@link KiteConnect}
     * instance configured with the session's access and public tokens.
     *
     * <p>A new instance is created per call because {@link KiteConnect} is not thread-safe.</p>
     *
     * @throws BrokerException if no active session is available
     */
    private KiteConnect kiteWithActiveSession() {
        BrokerSession session = sessionRepository.findActiveSession()
            .orElseThrow(() -> new BrokerException(
                "No active broker session — please log in via POST /v1/broker/login"));

        if (!session.isUsable()) {
            throw new BrokerException(
                "Broker session exists but is not usable (active=" + session.isActive() + ", expired=" + session.isExpired() + ")");
        }

        String apiKey = appProperties.broker().apiKey();
        KiteConnect kite = new KiteConnect(apiKey);
        kite.setAccessToken(session.accessToken());
        kite.setPublicToken(session.publicToken());

        // Register a session-expiry hook so the SDK notifies us when Kite returns 403
        kite.setSessionExpiryHook(() -> {
            log.warn("KiteBrokerClient: Kite session expiry hook fired (HTTP 403 received)");
            eventPublisher.publishEvent(
                new com.recurrentsolution.trading.runtime.event.SessionExpiredEvent(
                    "kite_token_expired", Instant.now()));
        });

        return kite;
    }

    /**
     * Convert a domain {@link OrderRequest} to the Kite SDK's {@link OrderParams}.
     */
    private static OrderParams toOrderParams(OrderRequest request) {
        OrderParams params = new OrderParams();
        params.exchange        = request.instrument().exchange();
        params.tradingsymbol   = request.instrument().tradingSymbol();
        params.transactionType = request.isBuy() ? "BUY" : "SELL";
        params.quantity        = request.quantity();
        params.orderType       = toKiteOrderType(request.orderType());
        params.product         = toKiteProductType(request.productType());
        params.validity        = "DAY";
        params.tag             = request.clientTag();

        if (request.orderType() == OrderType.LIMIT && request.limitPrice() != null) {
            params.price = request.limitPrice().amount().doubleValue();
        }

        return params;
    }

    private static String toKiteOrderType(OrderType type) {
        return switch (type) {
            case MARKET -> "MARKET";
            case LIMIT  -> "LIMIT";
            case SL     -> "SL";
            case SL_M   -> "SL-M";
        };
    }

    private static String toKiteProductType(ProductType type) {
        return switch (type) {
            case MIS  -> "MIS";
            case NRML -> "NRML";
            case CNC  -> "CNC";
        };
    }

    /**
     * Convert a Kite {@link Order} response to the domain {@link OrderStatusResponse}.
     */
    private static OrderStatusResponse toOrderStatusResponse(Order order) {
        int filledQty   = parseIntSafe(order.filledQuantity);
        Money avgPrice  = parseMoneyOrZero(order.averagePrice);
        return new OrderStatusResponse(
            order.orderId,
            order.status,
            filledQty,
            avgPrice,
            order.statusMessage
        );
    }

    /**
     * Kite sessions expire at 06:00 IST (00:30 UTC) the next calendar day.
     * We compute this conservatively as "06:00 IST tomorrow" relative to now.
     */
    private static Instant computeTokenExpiry() {
        java.time.ZoneId ist = java.time.ZoneId.of("Asia/Kolkata");
        java.time.LocalDate tomorrow = java.time.LocalDate.now(ist).plusDays(1);
        return tomorrow.atTime(6, 0)
                       .atZone(ist)
                       .toInstant();
    }

    private static Money toMoney(double value) {
        return Money.of(BigDecimal.valueOf(value));
    }

    private static int parseIntSafe(String s) {
        if (s == null || s.isBlank()) return 0;
        try { return Integer.parseInt(s.strip()); }
        catch (NumberFormatException e) { return 0; }
    }

    private static Money parseMoneyOrZero(String s) {
        if (s == null || s.isBlank() || "0".equals(s.strip())) return Money.ZERO;
        try { return Money.of(new BigDecimal(s.strip())); }
        catch (NumberFormatException e) { return Money.ZERO; }
    }

    private static String safePrefix(String s) {
        if (s == null || s.length() < 4) return "***";
        return s.substring(0, 4) + "***";
    }
}
