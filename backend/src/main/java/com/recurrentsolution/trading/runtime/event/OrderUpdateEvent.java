package com.recurrentsolution.trading.runtime.event;

import java.time.Instant;

/**
 * OrderUpdateEvent — fired when Kite's order update WebSocket pushes a status change
 * for one of our broker orders.
 *
 * <h2>Event flow</h2>
 * <pre>
 *   Kite WS → OnOrderUpdate.onOrderUpdate(Order)
 *                  ↓  (KiteWebSocketAdapter)
 *           publishEvent(OrderUpdateEvent)
 *                  ↓
 *   OrderUpdateHandler.onOrderUpdate(OrderUpdateEvent)
 *           @EventListener + @Transactional
 *           → BrokerOrderRepository.findByBrokerOrderId()
 *           → brokerOrder.recordFillUpdate() / recordRejected() / recordCancelled()
 *           → BrokerOrderRepository.save()
 *           → AuditEventRepository.save()
 * </pre>
 *
 * <h2>Why a Spring event?</h2>
 * <p>{@code KiteWebSocketAdapter} is an {@code infrastructure} component. It must not
 * import {@code application.service.OrderUpdateHandler} — that would invert the
 * hexagonal dependency rule. Publishing a Spring event crosses the layer boundary
 * through the {@link org.springframework.context.ApplicationEventPublisher} interface,
 * which the application layer exposes. The infrastructure layer only depends on the
 * event record itself (a plain Java record with no framework dependencies).</p>
 *
 * <h2>Threading note</h2>
 * <p>This event is published from the Kite WebSocket callback thread. Spring's default
 * synchronous event dispatch calls the listener on the same thread. The {@link OrderUpdateHandler}
 * listener is {@code @Transactional} — it will open a database connection on the WebSocket
 * callback thread. This is intentional: order fills must be persisted as quickly as possible,
 * and the WS callback thread is not time-critical for the tick data path (order updates are
 * low-frequency, unlike price ticks).</p>
 *
 * <h2>Architecture note</h2>
 * Runtime layer — pure data-carrier record with no framework imports.
 *
 * @param brokerOrderId    the Kite-assigned order ID (matches {@code broker_order.broker_order_id})
 * @param kiteStatus       the raw status string from Kite (e.g. {@code "COMPLETE"}, {@code "REJECTED"})
 * @param filledQuantity   cumulative filled quantity so far (0 if not yet filled)
 * @param averagePrice     weighted average fill price as a string (e.g. {@code "245.50"}); null if unfilled
 * @param statusMessage    rejection reason or status detail; null if order is proceeding normally
 * @param tradingSymbol    the instrument symbol (for logging)
 * @param receivedAt       when this update was received by our application
 * @param clientTag        Kite order tag (first 20 hex chars of internal order UUID); null if absent
 */
public record OrderUpdateEvent(
        String  brokerOrderId,
        String  kiteStatus,
        int     filledQuantity,
        String  averagePrice,
        String  statusMessage,
        String  tradingSymbol,
        Instant receivedAt,
        String  clientTag
) {}
