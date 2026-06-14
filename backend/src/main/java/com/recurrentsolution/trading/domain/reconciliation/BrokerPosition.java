package com.recurrentsolution.trading.domain.reconciliation;

import java.util.Objects;

/**
 * Net position at the broker for one instrument.
 */
public record BrokerPosition(
        long token,
        String tradingSymbol,
        String side,
        int quantity,
        String product
) {
    public BrokerPosition {
        if (token <= 0) throw new IllegalArgumentException("token must be positive");
        Objects.requireNonNull(tradingSymbol, "tradingSymbol must not be null");
        Objects.requireNonNull(side, "side must not be null");
        if (quantity <= 0) throw new IllegalArgumentException("quantity must be positive");
        Objects.requireNonNull(product, "product must not be null");
    }

    public String positionKey() {
        return token + ":" + side.toUpperCase();
    }
}
