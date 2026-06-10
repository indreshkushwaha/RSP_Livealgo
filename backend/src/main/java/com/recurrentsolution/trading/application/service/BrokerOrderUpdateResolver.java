package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.application.port.BrokerOrderRepository;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.runtime.event.OrderUpdateEvent;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Resolves {@link BrokerOrder} rows for Kite WebSocket order updates.
 *
 * <p>Handles the race where the WS callback arrives before {@code broker_order_id}
 * is committed by retrying briefly and falling back to client-tag lookup.</p>
 */
@Service
public class BrokerOrderUpdateResolver {

    private static final Logger log = LoggerFactory.getLogger(BrokerOrderUpdateResolver.class);

    private static final int MAX_RETRIES = 3;
    private static final long RETRY_DELAY_MS = 50;

    private final BrokerOrderRepository brokerOrderRepository;
    private final ScheduledExecutorService retryExecutor =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "broker-order-update-retry");
                t.setDaemon(true);
                return t;
            });

    public BrokerOrderUpdateResolver(BrokerOrderRepository brokerOrderRepository) {
        this.brokerOrderRepository = Objects.requireNonNull(brokerOrderRepository);
    }

    /**
     * Resolve an order by broker ID, then by Kite client tag if needed.
     * Heals {@code broker_order_id} on the row when found by tag before placement persist.
     */
    public Optional<BrokerOrder> resolve(OrderUpdateEvent event) {
        Objects.requireNonNull(event, "event must not be null");

        if (event.brokerOrderId() != null && !event.brokerOrderId().isBlank()) {
            Optional<BrokerOrder> byBrokerId =
                    brokerOrderRepository.findByBrokerOrderId(event.brokerOrderId());
            if (byBrokerId.isPresent()) {
                return byBrokerId;
            }
        }

        if (event.clientTag() != null && !event.clientTag().isBlank()) {
            return brokerOrderRepository.findByIdHexPrefix(event.clientTag().trim())
                    .map(order -> healBrokerOrderId(order, event));
        }

        return Optional.empty();
    }

    /**
     * Resolve immediately or schedule up to {@value MAX_RETRIES} retries at
     * {@value RETRY_DELAY_MS} ms intervals before logging a warning.
     */
    public void resolveOrRetry(OrderUpdateEvent event, Consumer<BrokerOrder> onResolved) {
        Objects.requireNonNull(event, "event must not be null");
        Objects.requireNonNull(onResolved, "onResolved must not be null");

        resolve(event).ifPresentOrElse(
                onResolved,
                () -> scheduleRetry(event, onResolved, 1));
    }

    private void scheduleRetry(OrderUpdateEvent event, Consumer<BrokerOrder> onResolved, int attempt) {
        if (attempt > MAX_RETRIES) {
            log.warn("BrokerOrderUpdateResolver: brokerOrderId=[{}] not found after {} retries — "
                     + "update will be caught by reconciliation",
                    event.brokerOrderId(), MAX_RETRIES);
            return;
        }

        retryExecutor.schedule(() -> {
            resolve(event).ifPresentOrElse(
                    onResolved,
                    () -> scheduleRetry(event, onResolved, attempt + 1));
        }, RETRY_DELAY_MS, TimeUnit.MILLISECONDS);
    }

    private BrokerOrder healBrokerOrderId(BrokerOrder order, OrderUpdateEvent event) {
        if (order.brokerOrderId() == null
                && event.brokerOrderId() != null
                && !event.brokerOrderId().isBlank()) {
            order.recordPlaced(event.brokerOrderId(), event.receivedAt());
            return brokerOrderRepository.save(order);
        }
        return order;
    }

    @PreDestroy
    void shutdown() {
        retryExecutor.shutdown();
    }
}
