package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.BrokerSessionStatusResponse;
import com.recurrentsolution.trading.application.port.AuditEventRepository;
import com.recurrentsolution.trading.application.port.BrokerAuthenticationPort;
import com.recurrentsolution.trading.application.port.BrokerClient;
import com.recurrentsolution.trading.application.port.BrokerCredentialRepository;
import com.recurrentsolution.trading.application.port.BrokerSessionRepository;
import com.recurrentsolution.trading.domain.audit.AuditEvent;
import com.recurrentsolution.trading.domain.common.BrokerName;
import com.recurrentsolution.trading.domain.credential.BrokerCredential;
import com.recurrentsolution.trading.domain.session.BrokerSession;
import com.recurrentsolution.trading.runtime.event.SessionActivatedEvent;
import com.recurrentsolution.trading.runtime.orchestrator.BrokerSessionManager;
import com.recurrentsolution.trading.shared.exception.EntityNotFoundException;
import com.recurrentsolution.trading.shared.exception.InvalidRequestException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;

/**
 * HandleZerodhaCallbackUseCase — complete the OAuth redirect and register an in-memory client.
 *
 * <p>Network call to Zerodha happens <strong>before</strong> the database transaction,
 * using the self-injection pattern (same as the former {@code BrokerLoginUseCase}).</p>
 */
@Service
public class HandleZerodhaCallbackUseCase {

    private final BrokerCredentialRepository credentialRepository;
    private final BrokerAuthenticationPort brokerAuthenticationPort;
    private final BrokerSessionRepository sessionRepository;
    private final AuditEventRepository auditEventRepository;
    private final BrokerSessionManager sessionManager;
    private final ApplicationEventPublisher eventPublisher;

    private HandleZerodhaCallbackUseCase self;

    public HandleZerodhaCallbackUseCase(
            BrokerCredentialRepository credentialRepository,
            BrokerAuthenticationPort brokerAuthenticationPort,
            BrokerSessionRepository sessionRepository,
            AuditEventRepository auditEventRepository,
            BrokerSessionManager sessionManager,
            ApplicationEventPublisher eventPublisher) {
        this.credentialRepository = Objects.requireNonNull(credentialRepository);
        this.brokerAuthenticationPort = Objects.requireNonNull(brokerAuthenticationPort);
        this.sessionRepository = Objects.requireNonNull(sessionRepository);
        this.auditEventRepository = Objects.requireNonNull(auditEventRepository);
        this.sessionManager = Objects.requireNonNull(sessionManager);
        this.eventPublisher = Objects.requireNonNull(eventPublisher);
    }

    public void setSelf(HandleZerodhaCallbackUseCase self) {
        this.self = self;
    }

    /**
     * Handle the Zerodha OAuth callback — NOT {@code @Transactional}.
     */
    public BrokerSessionStatusResponse handleCallback(String userId, String requestToken) {
        Objects.requireNonNull(userId, "userId must not be null");
        String token = requestToken == null ? null : requestToken.trim();
        if (token == null || token.isBlank()) {
            throw new InvalidRequestException("request_token must not be blank");
        }

        BrokerCredential credential = credentialRepository.findActiveByUserId(userId.trim())
            .orElseThrow(() -> new EntityNotFoundException(
                "No active broker credentials found for user. Save credentials first."));

        BrokerClient.SessionCredentials sessionCredentials =
            brokerAuthenticationPort.exchangeRequestToken(
                credential.apiKey().trim(),
                credential.apiSecret().trim(),
                token
            );

        BrokerSession saved = self.persistSessionAndRegisterClient(
            userId,
            credential.apiKey(),
            sessionCredentials
        );

        eventPublisher.publishEvent(new SessionActivatedEvent(
            userId,
            sessionCredentials.accessToken(),
            credential.apiKey(),
            sessionCredentials.userId(),
            Instant.now()
        ));

        return new BrokerSessionStatusResponse(
            true,
            saved.brokerUserId(),
            saved.tokenExpiry()
        );
    }

    @Transactional
    public BrokerSession persistSessionAndRegisterClient(
            String userId,
            String apiKey,
            BrokerClient.SessionCredentials credentials) {

        sessionRepository.deactivateAllByUserId(userId);

        BrokerSession session = BrokerSession.create(
            userId,
            BrokerName.ZERODHA,
            apiKey,
            credentials.accessToken(),
            credentials.publicToken(),
            credentials.userId(),
            credentials.username(),
            credentials.tokenExpiry()
        );

        BrokerSession saved = sessionRepository.save(session);

        sessionManager.registerClient(
            userId,
            credentials.userId(),
            credentials.accessToken(),
            credentials.publicToken(),
            apiKey,
            credentials.tokenExpiry()
        );

        auditEventRepository.save(AuditEvent.webSocketEvent(
            "Broker session created for user: " + userId + " brokerAccountId: " + credentials.userId(),
            "{\"userId\":\"" + userId + "\",\"brokerAccountId\":\"" + credentials.userId()
                + "\",\"expiry\":\"" + credentials.tokenExpiry() + "\"}"
        ));

        return saved;
    }
}
