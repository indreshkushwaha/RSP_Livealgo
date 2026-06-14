package com.recurrentsolution.trading.domain.order;

import java.util.Objects;
import java.util.UUID;

/**
 * Kite client order tag — first 20 hex chars of the internal order UUID (max 20 chars).
 */
public final class ClientOrderTag {

    private ClientOrderTag() {}

    public static String fromOrderId(UUID orderId) {
        Objects.requireNonNull(orderId, "orderId must not be null");
        return orderId.toString().replace("-", "").substring(0, 20);
    }
}
