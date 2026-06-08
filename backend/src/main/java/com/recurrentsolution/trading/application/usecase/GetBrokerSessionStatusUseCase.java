package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.BrokerSessionStatusResponse;
import com.recurrentsolution.trading.application.port.BrokerSessionRepository;
import com.recurrentsolution.trading.domain.session.BrokerSession;
import com.recurrentsolution.trading.runtime.orchestrator.BrokerSessionManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * GetBrokerSessionStatusUseCase — report whether a user has a live broker connection.
 *
 * <p>{@code connected} reflects the in-memory {@link BrokerSessionManager} state.
 * Metadata (brokerAccountId, expiryTime) comes from the persisted session when available.</p>
 */
@Service
public class GetBrokerSessionStatusUseCase {

    private final BrokerSessionRepository sessionRepository;
    private final BrokerSessionManager sessionManager;

    public GetBrokerSessionStatusUseCase(
            BrokerSessionRepository sessionRepository,
            BrokerSessionManager sessionManager) {
        this.sessionRepository = Objects.requireNonNull(sessionRepository);
        this.sessionManager = Objects.requireNonNull(sessionManager);
    }

    @Transactional(readOnly = true)
    public BrokerSessionStatusResponse execute(String userId) {
        Objects.requireNonNull(userId, "userId must not be null");

        boolean connected = sessionManager.containsClient(userId);

        return sessionRepository.findActiveByUserId(userId)
            .map(session -> new BrokerSessionStatusResponse(
                connected,
                session.brokerUserId(),
                session.tokenExpiry()
            ))
            .orElse(new BrokerSessionStatusResponse(false, null, null));
    }
}
