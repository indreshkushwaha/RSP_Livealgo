package com.recurrentsolution.trading.domain.common;

/**
 * Supported broker integrations.
 *
 * <h2>Database Contract</h2>
 * Values match the {@code broker_session_broker_name_check} CHECK constraint
 * in migration {@code V2__create_broker_session.sql}: {@code ('ZERODHA')}.
 *
 * Adding a new broker requires:
 * <ol>
 *   <li>Adding the new enum constant here</li>
 *   <li>A new Flyway migration to expand the CHECK constraint</li>
 *   <li>A new adapter class in {@code infrastructure.broker}</li>
 *   <li>Implementing the {@code BrokerClient} port for the new broker</li>
 * </ol>
 */
public enum BrokerName {

    /** Zerodha Kite Connect — the only supported broker in Phase 1. */
    ZERODHA
}
