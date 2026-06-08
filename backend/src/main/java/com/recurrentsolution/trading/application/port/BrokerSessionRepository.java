package com.recurrentsolution.trading.application.port;

import com.recurrentsolution.trading.domain.session.BrokerSession;

import java.util.List;
import java.util.Optional;

/**
 * BrokerSessionRepository — port for persisting and querying broker login sessions.
 *
 * <p>At most one active session per user per broker is enforced by a partial unique index
 * in {@code V10__add_broker_credential.sql}.</p>
 */
public interface BrokerSessionRepository {

    /** Persist a new session or update an existing one. */
    BrokerSession save(BrokerSession brokerSession);

    /**
     * Find the currently active broker session (any user).
     * Used by legacy single-tenant code paths until full multi-tenant routing is added.
     */
    Optional<BrokerSession> findActiveSession();

    /** Find the active session for a specific platform user. */
    Optional<BrokerSession> findActiveByUserId(String userId);

    /** All active sessions — used by startup recovery and expiry watcher. */
    List<BrokerSession> findAllActive();

    /** Mark all currently active sessions as inactive (global). */
    void deactivateAllSessions();

    /** Mark all active sessions for a user as inactive before creating a new one. */
    void deactivateAllByUserId(String userId);
}
