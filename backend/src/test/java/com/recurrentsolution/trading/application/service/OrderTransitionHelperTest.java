package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.application.port.BrokerClient;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.order.BrokerOrderStatus;
import com.recurrentsolution.trading.domain.order.OrderType;
import com.recurrentsolution.trading.domain.order.ProductType;
import com.recurrentsolution.trading.domain.common.TransactionSide;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("OrderTransitionHelper")
class OrderTransitionHelperTest {

    @Test
    @DisplayName("applyTransition updates OPEN order to COMPLETE on broker COMPLETE")
    void syncComplete() {
        BrokerOrder order = openOrder();
        BrokerClient.OrderStatusResponse response = new BrokerClient.OrderStatusResponse(
                "broker-99", "COMPLETE", 20, Money.of("55"), null);

        boolean changed = OrderTransitionHelper.applyTransition(order, response);

        assertThat(changed).isTrue();
        assertThat(order.status()).isEqualTo(BrokerOrderStatus.COMPLETE);
    }

    private static BrokerOrder openOrder() {
        return BrokerOrder.reconstitute(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "broker-99",
                Instrument.of(1L, "SENSEX2661175400CE", "BFO"),
                OrderType.MARKET, ProductType.NRML, TransactionSide.SELL,
                20, null, false, true,
                0, 20, 0, Money.ZERO,
                BrokerOrderStatus.OPEN, null,
                Instant.now(), null, null,
                Instant.now().minusSeconds(60), Instant.now());
    }
}
