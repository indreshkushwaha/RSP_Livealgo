package com.recurrentsolution.trading.domain.common;

/**
 * Supported broker integrations for per-user credential storage.
 *
 * <p>Values match the {@code broker_credential_broker_type_check} CHECK constraint
 * in migration {@code V10__add_broker_credential.sql}.</p>
 */
public enum BrokerType {

    /** Zerodha Kite Connect. */
    ZERODHA
}
