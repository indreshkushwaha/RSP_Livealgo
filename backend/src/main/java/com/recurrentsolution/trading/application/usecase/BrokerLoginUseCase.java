package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.BrokerLoginRequest;
import com.recurrentsolution.trading.application.dto.BrokerSessionResponse;
import com.recurrentsolution.trading.application.port.AuditEventRepository;
import com.recurrentsolution.trading.application.port.BrokerClient;
import com.recurrentsolution.trading.application.port.BrokerSessionRepository;
import com.recurrentsolution.trading.domain.audit.AuditEvent;
import com.recurrentsolution.trading.domain.common.BrokerName;
import com.recurrentsolution.trading.domain.session.BrokerSession;
import com.recurrentsolution.trading.runtime.event.SessionActivatedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;

/**
 * BrokerLoginUseCase — complete the Kite OAuth flow and persist an active session.
 *
 * <h2>The "no broker call in @Transactional" rule — applied here</h2>
 * <p>The Architecture Constitution states: broker calls must NEVER run inside a
 * database transaction. This method is structured to obey that rule:</p>
 *
 * <pre>
 *   login()              ← NOT @Transactional
 *     │
 *     ├─ brokerClient.generateSession()   ← network call, NO database connection held
 *     │
 *     ├─ persistSession()                 ← @Transactional, pure DB
 *     │     deactivateAllSessions()
 *     │     BrokerSession.create()
 *     │     brokerSessionRepository.save()
 *     │     auditEventRepository.save()
 *     │
 *     └─ publisher.publishEvent(SessionActivatedEvent)  ← fires after TX commits
 * </pre>
 *
 * <p>The {@code @Transactional} annotation is only on {@code persistSession()},
 * which is a separate public method on a Spring-managed bean. Spring's proxy
 * intercepts the transaction boundary correctly because the call crosses the
 * bean boundary (it is invoked via self-injection, not direct method call).</p>
 *
 * <h2>Self-injection pattern</h2>
 * {@code login()} calls {@code persistSession()} via the {@code self} reference
 * (injected in the constructor). This is necessary because Spring's @Transactional
 * proxy does NOT intercept self-calls (calls via {@code this}). Injecting the
 * proxy into itself ensures the @Transactional boundary is honoured.
 *
 * <h2>SessionActivatedEvent</h2>
 * After {@code persistSession()} commits, {@code login()} publishes a
 * {@link SessionActivatedEvent}. The infrastructure layer ({@code KiteWebSocketAdapter})
 * listens for this event and connects the tick data feed. This decouples the use case
 * from the WebSocket infrastructure — the use case only knows about the event interface,
 * not about any specific listener.
 */
@Service
public class BrokerLoginUseCase {

    private final BrokerClient           brokerClient;
    private final BrokerSessionRepository sessionRepository;
    private final AuditEventRepository   auditEventRepository;
    private final ApplicationEventPublisher eventPublisher;

    // Self-reference to the Spring proxy — enables @Transactional on persistSession()
    private BrokerLoginUseCase self;

    public BrokerLoginUseCase(
            BrokerClient brokerClient,
            BrokerSessionRepository sessionRepository,
            AuditEventRepository auditEventRepository,
            ApplicationEventPublisher eventPublisher) {
        this.brokerClient        = Objects.requireNonNull(brokerClient);
        this.sessionRepository   = Objects.requireNonNull(sessionRepository);
        this.auditEventRepository = Objects.requireNonNull(auditEventRepository);
        this.eventPublisher      = Objects.requireNonNull(eventPublisher);
    }

    /**
     * Called by Spring after construction to inject the proxied self-reference.
     * Required for @Transactional on {@link #persistSession} to take effect
     * when called from within the same bean.
     */
    public void setSelf(BrokerLoginUseCase self) {
        this.self = self;
    }

    /**
     * Execute the broker login flow.
     *
     * <p>This method is intentionally NOT {@code @Transactional}.
     * The broker call happens first. Only after it completes does the DB work begin.
     * After the DB transaction commits, a {@link SessionActivatedEvent} is published
     * so the WebSocket infrastructure can connect the tick feed.</p>
     *
     * @param request  the login request containing apiKey and requestToken
     * @return the created session response
     */
    public BrokerSessionResponse login(BrokerLoginRequest request) {
        Objects.requireNonNull(request, "request must not be null");

        // Step 1 — call broker (NO open transaction at this point)
        BrokerClient.SessionCredentials credentials =
            brokerClient.generateSession(request.apiKey(), request.requestToken());

        // Step 2 — persist session (isolated @Transactional via self proxy)
        BrokerSessionResponse response = self.persistSession(request.apiKey(), credentials);

        // Step 3 — fire event AFTER the transaction commits so the WS adapter
        // can safely read the persisted session if needed.
        eventPublisher.publishEvent(new SessionActivatedEvent(
            credentials.accessToken(),
            credentials.userId(),
            Instant.now()
        ));

        return response;
    }

    /**
     * Persist the new session and audit event in a single transaction.
     *
     * <p>This method is {@code public} so Spring's proxy can intercept it.
     * It should not be called directly from outside this class — use {@link #login}.</p>
     */
    @Transactional
    public BrokerSessionResponse persistSession(
            String apiKey,
            BrokerClient.SessionCredentials credentials) {

        // Deactivate any existing session before creating a new one.
        // The partial unique index on broker_session prevents two active sessions.
        sessionRepository.deactivateAllSessions();

        BrokerSession session = BrokerSession.create(
            BrokerName.ZERODHA,
            apiKey,
            credentials.accessToken(),
            credentials.publicToken(),
            credentials.userId(),
            credentials.username(),
            credentials.tokenExpiry()
        );

        BrokerSession saved = sessionRepository.save(session);

        auditEventRepository.save(AuditEvent.webSocketEvent(
            "Broker session created for user: " + credentials.userId(),
            "{\"userId\":\"" + credentials.userId() + "\",\"expiry\":\"" + credentials.tokenExpiry() + "\"}"
        ));

        return BrokerSessionResponse.from(saved);
    }
}
