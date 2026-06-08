package com.recurrentsolution.trading.runtime.scheduler;

import com.recurrentsolution.trading.application.port.BrokerSessionRepository;
import com.recurrentsolution.trading.domain.session.BrokerSession;
import com.recurrentsolution.trading.runtime.event.SessionExpiredEvent;
import com.recurrentsolution.trading.runtime.orchestrator.BrokerSessionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * SessionExpiryWatcher — scheduled job that detects and handles broker session expiry.
 */
@Component
public class SessionExpiryWatcher {

    private static final Logger log = LoggerFactory.getLogger(SessionExpiryWatcher.class);

    private static final long EXPIRY_BUFFER_SECONDS = 5 * 60L;

    private final BrokerSessionRepository sessionRepository;
    private final BrokerSessionManager sessionManager;
    private final ApplicationEventPublisher eventPublisher;

    public SessionExpiryWatcher(
            BrokerSessionRepository sessionRepository,
            BrokerSessionManager sessionManager,
            ApplicationEventPublisher eventPublisher) {
        this.sessionRepository = sessionRepository;
        this.sessionManager    = sessionManager;
        this.eventPublisher    = eventPublisher;
    }

    @Scheduled(fixedDelayString = "${app.trading.reconciliation.interval-ms:60000}")
    @Transactional
    public void checkSessionExpiry() {
        List<BrokerSession> activeSessions = sessionRepository.findAllActive();

        if (activeSessions.isEmpty()) {
            log.trace("SessionExpiryWatcher: no active sessions — nothing to check");
            return;
        }

        for (BrokerSession session : activeSessions) {
            if (!isAboutToExpireOrExpired(session)) {
                continue;
            }

            boolean alreadyExpired = session.isExpired();
            log.warn("SessionExpiryWatcher: session for userId=[{}] brokerAccountId=[{}] {} (expiry={}) — deactivating",
                    session.userId(),
                    session.brokerUserId(),
                    alreadyExpired ? "HAS EXPIRED" : "is about to expire within buffer period",
                    session.tokenExpiry());

            session.deactivate();
            sessionRepository.save(session);
            sessionManager.removeClient(session.userId());

            eventPublisher.publishEvent(new SessionExpiredEvent(
                    alreadyExpired ? "token_expired" : "token_expiry_imminent",
                    Instant.now()
            ));
        }
    }

    private static boolean isAboutToExpireOrExpired(BrokerSession session) {
        if (session.tokenExpiry() == null) return false;
        Instant bufferedExpiry = session.tokenExpiry().minusSeconds(EXPIRY_BUFFER_SECONDS);
        return Instant.now().isAfter(bufferedExpiry);
    }
}
