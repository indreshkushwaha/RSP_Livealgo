package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.application.port.*;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.order.BrokerOrderStatus;
import com.recurrentsolution.trading.domain.order.OrderType;
import com.recurrentsolution.trading.domain.order.ProductType;
import com.recurrentsolution.trading.domain.common.TransactionSide;
import com.recurrentsolution.trading.runtime.event.OrderUpdateEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ReconciliationService")
class ReconciliationServiceTest {

    @Mock private BrokerOrderRepository brokerOrderRepository;
    @Mock private RunRepository runRepository;
    @Mock private BrokerClient brokerClient;
    @Mock private BrokerSessionRepository sessionRepository;
    @Mock private AuditEventRepository auditEventRepository;
    @Mock private ApplicationEventPublisher eventPublisher;

    private ReconciliationService service;

    @BeforeEach
    void setUp() {
        service = new ReconciliationService(
                brokerOrderRepository, runRepository, brokerClient,
                sessionRepository, auditEventRepository, eventPublisher);
        service.setSelf(service);
    }

    @Test
    @DisplayName("applyUpdate publishes OrderUpdateEvent when order reaches terminal state")
    void applyUpdatePublishesOrderUpdateEvent() {
        UUID orderId = UUID.randomUUID();
        BrokerOrder order = openOrder(orderId);

        when(brokerOrderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(brokerOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        BrokerClient.OrderStatusResponse response = new BrokerClient.OrderStatusResponse(
                "broker-99", "COMPLETE", 20, Money.of("55.00"), null);

        boolean changed = service.applyUpdate(orderId, response);

        assertThat(changed).isTrue();

        ArgumentCaptor<OrderUpdateEvent> captor = ArgumentCaptor.forClass(OrderUpdateEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().brokerOrderId()).isEqualTo("broker-99");
        assertThat(captor.getValue().kiteStatus()).isEqualTo("COMPLETE");
    }

    private static BrokerOrder openOrder(UUID id) {
        return BrokerOrder.reconstitute(
                id, UUID.randomUUID(), UUID.randomUUID(), "broker-99",
                Instrument.of(1L, "SENSEX2661175400CE", "BFO"),
                OrderType.MARKET, ProductType.NRML, TransactionSide.SELL,
                20, null, false, true,
                0, 20, 0, Money.ZERO,
                BrokerOrderStatus.OPEN, null,
                Instant.now(), null, null,
                Instant.now().minusSeconds(60), Instant.now());
    }
}
