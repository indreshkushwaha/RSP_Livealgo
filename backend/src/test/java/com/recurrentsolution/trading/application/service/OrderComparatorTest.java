package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.common.TransactionSide;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.order.BrokerOrderStatus;
import com.recurrentsolution.trading.domain.order.ClientOrderTag;
import com.recurrentsolution.trading.domain.order.OrderType;
import com.recurrentsolution.trading.domain.order.ProductType;
import com.recurrentsolution.trading.domain.reconciliation.BrokerOrderSnapshot;
import com.recurrentsolution.trading.domain.reconciliation.MismatchType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("OrderComparator")
class OrderComparatorTest {

    private final OrderComparator comparator = new OrderComparator();

    private static final Instrument CE = Instrument.of(100L, "SENSEX2661175400CE", "BFO");
    private static final UUID RUN_ID = UUID.randomUUID();
    private static final UUID LEG_ID = UUID.randomUUID();

    @Test
    @DisplayName("ignores manual broker orders without client tag")
    void ignoresUntaggedManualOrders() {
        UUID orderId = UUID.randomUUID();
        BrokerOrder appOrder = completeOrder(orderId, "broker-algo-1");

        var mismatches = comparator.compare(
                List.of(appOrder),
                List.of(
                        snapshot("broker-manual", null, "COMPLETE"),
                        snapshot("broker-algo-1", ClientOrderTag.fromOrderId(orderId), "COMPLETE")));

        assertThat(mismatches).noneMatch(m -> m.type() == MismatchType.EXTRA_ORDER);
    }

    @Test
    @DisplayName("ignores algo-tagged orders from another run")
    void ignoresOtherRunTags() {
        UUID orderId = UUID.randomUUID();
        BrokerOrder appOrder = completeOrder(orderId, "broker-1");

        UUID otherOrderId = UUID.randomUUID();
        var mismatches = comparator.compare(
                List.of(appOrder),
                List.of(snapshot("broker-other", ClientOrderTag.fromOrderId(otherOrderId), "COMPLETE")));

        assertThat(mismatches).noneMatch(m -> m.type() == MismatchType.EXTRA_ORDER);
    }

    @Test
    @DisplayName("flags algo order at broker that is not linked in application")
    void flagsMissingAlgoOrderLink() {
        UUID placedId = UUID.randomUUID();
        UUID pendingId = UUID.randomUUID();
        String pendingTag = ClientOrderTag.fromOrderId(pendingId);

        BrokerOrder placed = completeOrder(placedId, "broker-known");
        BrokerOrder pending = BrokerOrder.reconstitute(
                pendingId, RUN_ID, LEG_ID, null,
                CE, OrderType.MARKET, ProductType.NRML, TransactionSide.SELL,
                20, null, true, false,
                0, 20, 0, Money.ZERO,
                BrokerOrderStatus.PENDING_PLACEMENT, null,
                null, null, null,
                Instant.now(), Instant.now());

        var mismatches = comparator.compare(
                List.of(placed, pending),
                List.of(
                        snapshot("broker-known", ClientOrderTag.fromOrderId(placedId), "COMPLETE"),
                        snapshot("broker-at-broker", pendingTag, "COMPLETE")));

        assertThat(mismatches).anyMatch(m ->
                m.type() == MismatchType.EXTRA_ORDER
                        && "broker-at-broker".equals(m.brokerOrderId()));
    }

    private static BrokerOrder completeOrder(UUID orderId, String brokerOrderId) {
        return BrokerOrder.reconstitute(
                orderId, RUN_ID, LEG_ID, brokerOrderId,
                CE, OrderType.MARKET, ProductType.NRML, TransactionSide.SELL,
                20, null, true, false,
                20, 0, 0, Money.of("50"),
                BrokerOrderStatus.COMPLETE, null,
                Instant.now(), Instant.now(), Instant.now(),
                Instant.now(), Instant.now());
    }

    private static BrokerOrderSnapshot snapshot(String brokerOrderId, String clientTag, String status) {
        return new BrokerOrderSnapshot(
                brokerOrderId, clientTag, CE, status, 20, Money.of("50"), null, false);
    }
}
