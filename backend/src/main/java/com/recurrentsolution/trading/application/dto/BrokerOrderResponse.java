package com.recurrentsolution.trading.application.dto;

import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.order.BrokerOrderStatus;
import com.recurrentsolution.trading.domain.order.OrderType;
import com.recurrentsolution.trading.domain.order.ProductType;
import com.recurrentsolution.trading.domain.common.TransactionSide;

import java.time.Instant;
import java.util.UUID;

/** Detail view of a single BrokerOrder. */
public record BrokerOrderResponse(
        UUID              id,
        UUID              legId,
        String            brokerOrderId,
        String            tradingSymbol,
        OrderType         orderType,
        ProductType       productType,
        TransactionSide   transactionSide,
        int               quantity,
        int               filledQuantity,
        String            limitPrice,
        String            averagePrice,
        BrokerOrderStatus status,
        String            statusMessage,
        boolean           isEntryOrder,
        boolean           isExitOrder,
        Instant           placedAt,
        Instant           filledAt
) {
    public static BrokerOrderResponse from(BrokerOrder o) {
        return new BrokerOrderResponse(
            o.id(),
            o.legId(),
            o.brokerOrderId(),
            o.instrument().tradingSymbol(),
            o.orderType(),
            o.productType(),
            o.transactionSide(),
            o.quantity(),
            o.filledQuantity(),
            o.limitPrice()    != null ? o.limitPrice().amount().toPlainString()    : null,
            o.averagePrice()  != null ? o.averagePrice().amount().toPlainString()  : null,
            o.status(),
            o.statusMessage(),
            o.isEntryOrder(),
            o.isExitOrder(),
            o.placedAt(),
            o.filledAt()
        );
    }
}
