package com.recurrentsolution.trading.bootstrap;

import com.recurrentsolution.trading.application.port.BrokerSessionRepository;
import com.recurrentsolution.trading.domain.session.BrokerSession;
import com.recurrentsolution.trading.runtime.orchestrator.BrokerSessionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * BrokerSessionBootstrapService — recover active broker sessions on startup.
 *
 * <p>Loads non-expired sessions from the database and registers in-memory
 * {@link com.zerodhatech.kiteconnect.KiteConnect} clients in {@link BrokerSessionManager}.</p>
 */
@Component
public class BrokerSessionBootstrapService implements ApplicationListener<ApplicationReadyEvent> {

    private static final Logger log = LoggerFactory.getLogger(BrokerSessionBootstrapService.class);

    private final BrokerSessionRepository sessionRepository;
    private final BrokerSessionManager sessionManager;

    public BrokerSessionBootstrapService(
            BrokerSessionRepository sessionRepository,
            BrokerSessionManager sessionManager) {
        this.sessionRepository = sessionRepository;
        this.sessionManager = sessionManager;
    }

    @Override
    @Transactional
    public void onApplicationEvent(ApplicationReadyEvent event) {
        int registered = 0;
        int expired = 0;

        for (BrokerSession session : sessionRepository.findAllActive()) {
            if (session.isExpired()) {
                session.deactivate();
                sessionRepository.save(session);
                expired++;
                log.warn("BrokerSessionBootstrapService: deactivated expired session for userId=[{}]",
                        session.userId());
                continue;
            }

            sessionManager.registerClient(
                session.userId(),
                session.brokerUserId(),
                session.accessToken(),
                session.publicToken(),
                session.apiKey(),
                session.tokenExpiry()
            );
            registered++;
        }

        log.info("BrokerSessionBootstrapService: registered {} active session(s), deactivated {} expired",
                registered, expired);
    }
}
