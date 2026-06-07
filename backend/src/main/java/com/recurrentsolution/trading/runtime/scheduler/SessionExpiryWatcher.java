package com.recurrentsolution.trading.runtime.scheduler;

import com.recurrentsolution.trading.application.port.BrokerSessionRepository;
import com.recurrentsolution.trading.domain.session.BrokerSession;
import com.recurrentsolution.trading.runtime.event.SessionExpiredEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * SessionExpiryWatcher — scheduled job that detects and handles broker session expiry.
 *
 * <h2>Why a watcher?</h2>
 * <p>Kite sessions expire at 06:00 IST every morning. The {@code KiteBrokerClient}
 * registers a {@code sessionExpiryHook} that fires when a REST API call returns HTTP 403.
 * But if no REST calls are made overnight (e.g. between market close and midnight), the
 * hook never fires. This watcher provides a safety net: it polls the active session's
 * {@code tokenExpiry} on a schedule and triggers cleanup proactively.</p>
 *
 * <h2>What happens on detection</h2>
 * <ol>
 *   <li>The active session is marked inactive in the database (via {@code deactivateAllSessions()}).</li>
 *   <li>A {@link SessionExpiredEvent} is published, which causes:
 *       <ul>
 *         <li>{@code KiteWebSocketAdapter} to disconnect the tick feed</li>
 *         <li>{@code QuoteCache} to clear stale prices</li>
 *       </ul>
 *   </li>
 * </ol>
 *
 * <h2>Idempotency</h2>
 * <p>This watcher checks {@link BrokerSession#isExpired()} before acting. If no session is
 * active, or the session is already marked inactive, nothing happens. It is safe to run
 * this check more frequently than once per minute.</p>
 *
 * <h2>Scheduling configuration</h2>
 * The check interval is configurable via {@code app.trading.reconciliation.interval-ms}
 * (default 60 seconds). This reuses the reconciliation interval because both jobs run on
 * a similar cadence and share the same operational concern of "detect stale state".
 *
 * <h2>Architecture note</h2>
 * Runtime layer — bridges the scheduled task infrastructure to the application port
 * ({@link BrokerSessionRepository}) and event publisher. No JPA or SDK imports.
 */
@Component
public class SessionExpiryWatcher {

    private static final Logger log = LoggerFactory.getLogger(SessionExpiryWatcher.class);

    /**
     * Extra buffer before declaring a session expired.
     * We deactivate 5 minutes before the actual expiry to avoid placing orders
     * with a token that is about to expire mid-flight.
     */
    private static final long EXPIRY_BUFFER_SECONDS = 5 * 60L;

    private final BrokerSessionRepository  sessionRepository;
    private final ApplicationEventPublisher eventPublisher;

    public SessionExpiryWatcher(
            BrokerSessionRepository sessionRepository,
            ApplicationEventPublisher eventPublisher) {
        this.sessionRepository = sessionRepository;
        this.eventPublisher    = eventPublisher;
    }

    /**
     * Check the active session for expiry. Runs every 60 seconds.
     *
     * <p>Fixed-delay ensures the next check starts 60 seconds after the current one
     * completes — avoiding overlap if a DB call takes longer than expected.</p>
     */
    @Scheduled(fixedDelayString = "${app.trading.reconciliation.interval-ms:60000}")
    @Transactional
    public void checkSessionExpiry() {
        Optional<BrokerSession> sessionOpt = sessionRepository.findActiveSession();

        if (sessionOpt.isEmpty()) {
            log.trace("SessionExpiryWatcher: no active session — nothing to check");
            return;
        }

        BrokerSession session = sessionOpt.get();

        if (!isAboutToExpireOrExpired(session)) {
            log.trace("SessionExpiryWatcher: session for userId=[{}] is valid until [{}]",
                    session.brokerUserId(), session.tokenExpiry());
            return;
        }

        boolean alreadyExpired = session.isExpired();
        log.warn("SessionExpiryWatcher: session for userId=[{}] {} (expiry={}) — deactivating",
                session.brokerUserId(),
                alreadyExpired ? "HAS EXPIRED" : "is about to expire within buffer period",
                session.tokenExpiry());

        // Deactivate in DB so kiteWithActiveSession() immediately returns empty
        sessionRepository.deactivateAllSessions();

        // Notify infrastructure layer (WebSocket disconnect, cache clear)
        eventPublisher.publishEvent(new SessionExpiredEvent(
                alreadyExpired ? "token_expired" : "token_expiry_imminent",
                Instant.now()
        ));
    }

    /**
     * Returns {@code true} if the session has already expired OR will expire within
     * the {@link #EXPIRY_BUFFER_SECONDS} grace period.
     */
    private static boolean isAboutToExpireOrExpired(BrokerSession session) {
        if (session.tokenExpiry() == null) return false;
        Instant bufferedExpiry = session.tokenExpiry().minusSeconds(EXPIRY_BUFFER_SECONDS);
        return Instant.now().isAfter(bufferedExpiry);
    }
}
