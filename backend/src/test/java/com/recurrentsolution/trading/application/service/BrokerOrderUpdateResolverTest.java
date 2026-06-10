package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.application.port.BrokerOrderRepository;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.order.BrokerOrderStatus;
import com.recurrentsolution.trading.domain.order.OrderType;
import com.recurrentsolution.trading.domain.order.ProductType;
import com.recurrentsolution.trading.domain.common.TransactionSide;
import com.recurrentsolution.trading.runtime.event.OrderUpdateEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("BrokerOrderUpdateResolver")
class BrokerOrderUpdateResolverTest {

    @Mock private BrokerOrderRepository brokerOrderRepository;

    private BrokerOrderUpdateResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new BrokerOrderUpdateResolver(brokerOrderRepository);
    }

    @AfterEach
    void tearDown() {
        resolver.shutdown();
    }

    @Test
    @DisplayName("resolve finds order by broker order id")
    void resolveByBrokerOrderId() {
        BrokerOrder order = sampleOrder(null);
        OrderUpdateEvent event = event("broker-123", null);

        when(brokerOrderRepository.findByBrokerOrderId("broker-123")).thenReturn(Optional.of(order));

        assertThat(resolver.resolve(event)).contains(order);
    }

    @Test
    @DisplayName("resolve falls back to client tag and heals broker order id")
    void resolveByClientTagHealsBrokerId() {
        UUID orderId = UUID.fromString("9d45a347-6ba1-412b-8471-53e64e38dd99");
        BrokerOrder pending = sampleOrderWithId(orderId, null);
        String tag = "9d45a3476ba1412b8471";
        OrderUpdateEvent event = event("broker-456", tag);

        when(brokerOrderRepository.findByBrokerOrderId("broker-456")).thenReturn(Optional.empty());
        when(brokerOrderRepository.findByIdHexPrefix(tag)).thenReturn(Optional.of(pending));
        when(brokerOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Optional<BrokerOrder> resolved = resolver.resolve(event);

        assertThat(resolved).isPresent();
        assertThat(resolved.get().brokerOrderId()).isEqualTo("broker-456");
        assertThat(resolved.get().status()).isEqualTo(BrokerOrderStatus.OPEN);
        verify(brokerOrderRepository).save(pending);
    }

    @Test
    @DisplayName("resolveOrRetry succeeds on delayed availability")
    void retryResolvesAfterInitialMiss() throws Exception {
        BrokerOrder order = sampleOrder("broker-late");
        OrderUpdateEvent event = event("broker-late", null);
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<BrokerOrder> captured = new AtomicReference<>();

        when(brokerOrderRepository.findByBrokerOrderId("broker-late"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(order));

        resolver.resolveOrRetry(event, o -> {
            captured.set(o);
            latch.countDown();
        });

        assertThat(latch.await(500, TimeUnit.MILLISECONDS)).isTrue();
        assertThat(captured.get()).isSameAs(order);
        verify(brokerOrderRepository, atLeast(2)).findByBrokerOrderId("broker-late");
    }

    private static OrderUpdateEvent event(String brokerOrderId, String clientTag) {
        return new OrderUpdateEvent(
                brokerOrderId, "COMPLETE", 20, "50.00",
                null, "SENSEX2661175400CE", Instant.now(), clientTag);
    }

    private static BrokerOrder sampleOrder(String brokerOrderId) {
        return sampleOrderWithId(UUID.randomUUID(), brokerOrderId);
    }

    private static BrokerOrder sampleOrderWithId(UUID id, String brokerOrderId) {
        return BrokerOrder.reconstitute(
                id, UUID.randomUUID(), UUID.randomUUID(), brokerOrderId,
                Instrument.of(1L, "SENSEX2661175400CE", "BFO"),
                OrderType.MARKET, ProductType.NRML, TransactionSide.BUY,
                20, null, true, false,
                0, 20, 0, Money.ZERO,
                BrokerOrderStatus.PENDING_PLACEMENT, null,
                null, null, null,
                Instant.now().minusSeconds(10), Instant.now());
    }
}
