package com.recurrentsolution.trading.domain.session;

/**
 * High-level status of a user's broker session for API responses.
 */
public enum BrokerSessionStatus {

    /** Session is active and the in-memory client is registered. */
    ACTIVE,

    /** Session record exists but the token has passed its expiry time. */
    EXPIRED,

    /** Session is inactive or not present — user must reconnect. */
    INVALID
}
