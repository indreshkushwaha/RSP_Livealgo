package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.BrokerSessionStatusResponse;
import com.recurrentsolution.trading.application.port.BrokerCredentialRepository;
import com.recurrentsolution.trading.application.port.BrokerSessionRepository;
import com.recurrentsolution.trading.domain.credential.BrokerCredential;
import com.recurrentsolution.trading.domain.session.BrokerSession;
import com.recurrentsolution.trading.runtime.orchestrator.BrokerSessionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.Optional;

/**
 * GetBrokerSessionStatusUseCase — report whether a user has a live broker connection.
 *
 * <p>Resolves the session for the authenticated user. If OAuth was completed under a
 * different platform user id (stale sessionStorage, account change), an active session
 * whose API key matches the user's saved credentials is reassigned to the current user.</p>
 */
@Service
public class GetBrokerSessionStatusUseCase {

    private static final Logger log = LoggerFactory.getLogger(GetBrokerSessionStatusUseCase.class);

    private final BrokerSessionRepository sessionRepository;
    private final BrokerCredentialRepository credentialRepository;
    private final BrokerSessionManager sessionManager;

    public GetBrokerSessionStatusUseCase(
            BrokerSessionRepository sessionRepository,
            BrokerCredentialRepository credentialRepository,
            BrokerSessionManager sessionManager) {
        this.sessionRepository = Objects.requireNonNull(sessionRepository);
        this.credentialRepository = Objects.requireNonNull(credentialRepository);
        this.sessionManager = Objects.requireNonNull(sessionManager);
    }

    @Transactional
    public BrokerSessionStatusResponse execute(String userId) {
        Objects.requireNonNull(userId, "userId must not be null");

        return resolveSession(userId)
            .map(session -> new BrokerSessionStatusResponse(
                session.isUsable(),
                session.brokerUserId(),
                session.tokenExpiry()
            ))
            .orElse(new BrokerSessionStatusResponse(false, null, null));
    }

    private Optional<BrokerSession> resolveSession(String userId) {
        Optional<BrokerSession> direct = sessionRepository.findActiveByUserId(userId);
        if (direct.isPresent()) {
            ensureSessionManagerRegistered(direct.get(), userId);
            return direct;
        }
        return findAndReassignOrphanedSession(userId);
    }

    /**
     * Active session exists under another platform user but shares this user's API key.
     */
    private Optional<BrokerSession> findAndReassignOrphanedSession(String userId) {
        Optional<BrokerCredential> credential = credentialRepository.findActiveByUserId(userId);
        if (credential.isEmpty()) {
            return Optional.empty();
        }

        String apiKey = credential.get().apiKey();
        return sessionRepository.findAllActive().stream()
            .filter(session -> session.apiKey().equals(apiKey))
            .findFirst()
            .map(orphaned -> reassignSession(orphaned, userId));
    }

    private BrokerSession reassignSession(BrokerSession session, String newUserId) {
        if (session.userId().equals(newUserId)) {
            ensureSessionManagerRegistered(session, newUserId);
            return session;
        }

        String previousUserId = session.userId();
        BrokerSession reassigned = session.reassignToUser(newUserId);
        BrokerSession saved = sessionRepository.save(reassigned);

        sessionManager.removeClient(previousUserId);
        ensureSessionManagerRegistered(saved, newUserId);

        log.info("GetBrokerSessionStatusUseCase: reassigned broker session {} from userId=[{}] to userId=[{}]",
                saved.brokerUserId(), previousUserId, newUserId);

        return saved;
    }

    private void ensureSessionManagerRegistered(BrokerSession session, String userId) {
        if (!session.isUsable()) {
            return;
        }
        if (sessionManager.containsClient(userId)) {
            return;
        }
        sessionManager.registerClient(
            userId,
            session.brokerUserId(),
            session.accessToken(),
            session.publicToken(),
            session.apiKey(),
            session.tokenExpiry()
        );
    }
}
