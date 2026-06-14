package com.recurrentsolution.trading.infrastructure.broker;

import com.recurrentsolution.trading.application.port.BrokerClient;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.order.OrderType;
import com.recurrentsolution.trading.domain.order.ProductType;
import com.recurrentsolution.trading.domain.reconciliation.BrokerPosition;
import com.recurrentsolution.trading.runtime.event.SessionExpiredEvent;
import com.recurrentsolution.trading.runtime.orchestrator.BrokerClientContext;
import com.recurrentsolution.trading.runtime.orchestrator.BrokerSessionManager;
import com.recurrentsolution.trading.shared.exception.BrokerException;
import com.zerodhatech.kiteconnect.KiteConnect;
import com.zerodhatech.kiteconnect.kitehttp.exceptions.KiteException;
import com.zerodhatech.models.Depth;
import com.zerodhatech.models.Order;
import com.zerodhatech.models.OrderParams;
import com.zerodhatech.models.OrderResponse;
import com.zerodhatech.models.Position;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * KiteBrokerClient — infrastructure implementation of {@link BrokerClient}.
 *
 * <p>Obtains {@link KiteConnect} instances exclusively from {@link BrokerSessionManager}.
 * Never reads API keys, secrets, or access tokens from environment variables.</p>
 */
@Component
public class KiteBrokerClient implements BrokerClient {

    private static final Logger log = LoggerFactory.getLogger(KiteBrokerClient.class);

    private static final String ORDER_VARIETY = "regular";

    private final BrokerSessionManager sessionManager;
    private final ApplicationEventPublisher eventPublisher;

    public KiteBrokerClient(
            BrokerSessionManager sessionManager,
            ApplicationEventPublisher eventPublisher) {
        this.sessionManager  = sessionManager;
        this.eventPublisher  = eventPublisher;
    }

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
            OrderResponse response = kite.placeOrder(params, ORDER_VARIETY);
            log.info("KiteBrokerClient.placeOrder: success brokerOrderId={}", response.orderId);
            return response.orderId;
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
    public List<BrokerPosition> fetchPositions() {
        KiteConnect kite = kiteWithActiveSession();
        log.debug("KiteBrokerClient.fetchPositions");

        try {
            Map<String, List<Position>> raw = kite.getPositions();
            List<Position> net = raw.getOrDefault("net", List.of());
            List<BrokerPosition> result = new ArrayList<>();

            for (Position pos : net) {
                int qty = pos.netQuantity;
                if (qty == 0) continue;

                String product = pos.product != null ? pos.product.toUpperCase() : "";
                if (!product.equals("MIS") && !product.equals("NRML")) continue;

                String side = qty > 0 ? "BUY" : "SELL";
                long token = parseLongSafe(pos.instrumentToken);
                if (token <= 0) continue;

                result.add(new BrokerPosition(
                        token,
                        pos.tradingSymbol != null ? pos.tradingSymbol : "",
                        side,
                        Math.abs(qty),
                        product));
            }

            return result;
        } catch (KiteException e) {
            throw new BrokerException(
                "Kite error fetching positions [code=" + e.code + "]: " + e.message,
                e, false);
        } catch (IOException e) {
            throw new BrokerException("Network error fetching positions", e, true);
        } catch (Exception e) {
            throw new BrokerException(
                "Unexpected error fetching positions: " + e.getMessage(),
                e, false);
        }
    }

    @Override
    public Optional<OrderStatusResponse> fetchOrderByTag(String clientTag) {
        if (clientTag == null || clientTag.isBlank()) return Optional.empty();
        KiteConnect kite = kiteWithActiveSession();
        String tag = clientTag.trim();

        try {
            return kite.getOrders().stream()
                    .filter(o -> tag.equals(o.tag))
                    .findFirst()
                    .map(KiteBrokerClient::toOrderStatusResponse);
        } catch (KiteException e) {
            throw new BrokerException(
                "Kite error fetching order by tag [code=" + e.code + "]: " + e.message,
                e, false);
        } catch (IOException e) {
            throw new BrokerException("Network error fetching order by tag", e, true);
        } catch (Exception e) {
            throw new BrokerException(
                "Unexpected error fetching order by tag: " + e.getMessage(),
                e, false);
        }
    }

    @Override
    public List<OrderStatusResponse> fetchOrdersForInstruments(List<Instrument> instruments) {
        if (instruments == null || instruments.isEmpty()) return List.of();

        Set<String> symbols = instruments.stream()
                .map(i -> i.exchange() + ":" + i.tradingSymbol())
                .collect(Collectors.toSet());

        KiteConnect kite = kiteWithActiveSession();

        try {
            return kite.getOrders().stream()
                    .filter(o -> {
                        String key = (o.exchange != null ? o.exchange : "") + ":"
                                + (o.tradingSymbol != null ? o.tradingSymbol : "");
                        return symbols.contains(key);
                    })
                    .map(KiteBrokerClient::toOrderStatusResponse)
                    .toList();
        } catch (KiteException e) {
            throw new BrokerException(
                "Kite error fetching orders [code=" + e.code + "]: " + e.message,
                e, false);
        } catch (IOException e) {
            throw new BrokerException("Network error fetching orders", e, true);
        } catch (Exception e) {
            throw new BrokerException(
                "Unexpected error fetching orders: " + e.getMessage(),
                e, false);
        }
    }

    @Override
    public List<QuoteResponse> fetchQuotes(List<Instrument> instruments) {
        KiteConnect kite = kiteWithActiveSession();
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
    public List<InstrumentDetail> getInstruments(String exchange) {
        KiteConnect kite = kiteWithActiveSession();
        log.info("KiteBrokerClient.getInstruments: exchange={}", exchange);

        try {
            List<com.zerodhatech.models.Instrument> rawInstruments = kite.getInstruments(exchange);
            List<InstrumentDetail> result = new ArrayList<>(rawInstruments.size());

            for (com.zerodhatech.models.Instrument raw : rawInstruments) {
                LocalDate expiry = null;
                if (raw.getExpiry() != null) {
                    expiry = raw.getExpiry().toInstant()
                            .atZone(ZoneId.of("Asia/Kolkata"))
                            .toLocalDate();
                }

                result.add(new InstrumentDetail(
                        raw.getInstrument_token(),
                        raw.getTradingsymbol(),
                        raw.getName(),
                        raw.getExchange(),
                        expiry,
                        raw.getInstrument_type(),
                        raw.getStrike()
                ));
            }

            log.info("KiteBrokerClient.getInstruments: fetched {} instruments for exchange={}",
                    result.size(), exchange);
            return result;
        } catch (KiteException e) {
            throw new BrokerException(
                "Kite error fetching instruments [code=" + e.code + "]: " + e.message,
                e, false);
        } catch (IOException e) {
            throw new BrokerException(
                "Network error fetching instruments for exchange=" + exchange,
                e, true);
        } catch (Exception e) {
            throw new BrokerException(
                "Unexpected error fetching instruments: " + e.getMessage(),
                e, false);
        }
    }

    /**
     * Resolve the first usable in-memory Kite client.
     *
     * <p>Until Phase 22 adds request-scoped user routing, the platform uses the sole
     * registered client from {@link BrokerSessionManager}. {@link RunOrchestrator} does
     * not pass userId — it relies on this single active session model.</p>
     */
    private KiteConnect kiteWithActiveSession() {
        BrokerClientContext ctx = sessionManager.allClients().stream()
            .filter(BrokerClientContext::isUsable)
            .findFirst()
            .orElseThrow(() -> new BrokerException(
                "No active broker session — please connect via POST /v1/broker/connect"));

        KiteConnect kite = ctx.kiteConnect();

        kite.setSessionExpiryHook(() -> {
            log.warn("KiteBrokerClient: Kite session expiry hook fired for userId=[{}]", ctx.userId());
            sessionManager.removeClient(ctx.userId());
            eventPublisher.publishEvent(
                new SessionExpiredEvent("kite_token_expired", Instant.now()));
        });

        return kite;
    }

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

        if (request.orderType() == OrderType.MARKET || request.orderType() == OrderType.SL_M) {
            // Required by Kite for API market orders (BFO/NFO/MCX etc.)
            params.marketProtection = -1;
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

    private static OrderStatusResponse toOrderStatusResponse(Order order) {
        int filledQty  = parseIntSafe(order.filledQuantity);
        Money avgPrice = parseMoneyOrZero(order.averagePrice);

        Instrument instrument = null;
        if (order.tradingSymbol != null && order.exchange != null) {
            instrument = Instrument.of(1L, order.tradingSymbol, order.exchange);
        }

        boolean isBuy = order.transactionType != null
                && "BUY".equalsIgnoreCase(order.transactionType);

        return new OrderStatusResponse(
            order.orderId,
            order.status,
            filledQty,
            avgPrice,
            order.statusMessage,
            order.tag,
            instrument,
            isBuy
        );
    }

    private static Money toMoney(double value) {
        return Money.of(BigDecimal.valueOf(value));
    }

    private static int parseIntSafe(String s) {
        if (s == null || s.isBlank()) return 0;
        try { return Integer.parseInt(s.strip()); }
        catch (NumberFormatException e) { return 0; }
    }

    private static long parseLongSafe(String s) {
        if (s == null || s.isBlank()) return 0L;
        try { return Long.parseLong(s.strip()); }
        catch (NumberFormatException e) { return 0L; }
    }

    private static Money parseMoneyOrZero(String s) {
        if (s == null || s.isBlank() || "0".equals(s.strip())) return Money.ZERO;
        try { return Money.of(new BigDecimal(s.strip())); }
        catch (NumberFormatException e) { return Money.ZERO; }
    }
}
