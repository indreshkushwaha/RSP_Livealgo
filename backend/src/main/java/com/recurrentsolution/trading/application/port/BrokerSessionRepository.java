package com.recurrentsolution.trading.application.port;

import com.recurrentsolution.trading.domain.session.BrokerSession;

import java.util.Optional;

/**
 * BrokerSessionRepository — port for persisting and querying broker login sessions.
 *
 * <p>At most ONE session is active at a time. This is enforced by both the
 * partial unique index in {@code V2__create_broker_session.sql} and the application
 * logic in the broker login use case.</p>
 */
public interface BrokerSessionRepository {

    /** Persist a new session or update an existing one. */
    BrokerSession save(BrokerSession brokerSession);

    /**
     * Find the currently active broker session.
     * Returns {@code Optional.empty()} if no session is active (broker not logged in).
     */
    Optional<BrokerSession> findActiveSession();

    /**
     * Mark all currently active sessions as inactive.
     * Called on login to prevent duplicate active sessions before creating a new one.
     * Must be called inside a transaction that is committed before {@link #save(BrokerSession)}.
     */
    void deactivateAllSessions();
}
