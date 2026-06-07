package com.recurrentsolution.trading.runtime.event;

import java.time.Instant;

/**
 * SessionActivatedEvent — fired when a broker session becomes active and usable.
 *
 * <h2>Event flow</h2>
 * <pre>
 *   POST /v1/broker/login
 *       → BrokerLoginUseCase.login()
 *           → brokerClient.generateSession()      ← network call, no DB
 *           → self.persistSession()               ← @Transactional DB write
 *           → publisher.publishEvent(SessionActivatedEvent)
 *
 *   KiteWebSocketAdapter.onSessionActivated()    ← @EventListener
 *       → connect(accessToken)
 *       → subscribe(desiredTokens)
 *
 *   TokenSubscriptionRegistry (any active runs)  ← @EventListener
 *       → updateSubscriptions(tokens)
 * </pre>
 *
 * <h2>Why an event and not a direct call?</h2>
 * <p>{@code BrokerLoginUseCase} lives in the {@code application} layer. It must not
 * import or depend on {@code KiteWebSocketAdapter} or any {@code infrastructure} class —
 * that would invert the dependency direction (application → infrastructure), violating
 * hexagonal architecture. Publishing a Spring application event decouples the layers:
 * the use case publishes to an interface ({@link org.springframework.context.ApplicationEventPublisher}),
 * and any number of infrastructure listeners react independently.</p>
 *
 * <h2>Transaction boundary note</h2>
 * <p>Spring application events fired via {@code ApplicationEventPublisher.publishEvent()}
 * are, by default, delivered synchronously within the same thread. Since
 * {@code persistSession()} is {@code @Transactional}, the event listener will be
 * called while the transaction is still open. The WebSocket {@code connect()} call
 * in the listener is non-blocking (it starts the KiteTicker asynchronously), so
 * this does not hold the connection for long.</p>
 *
 * <h2>Architecture note</h2>
 * Runtime layer — pure data carrier with no Spring or JPA dependencies.
 * The event publisher ({@link org.springframework.context.ApplicationEventPublisher}) is
 * a Spring interface, but it lives in the application layer bean, not here.
 *
 * @param accessToken  the Kite access token for the new session — used by
 *                     {@code KiteWebSocketAdapter} to connect the tick feed
 * @param userId       the Kite user ID (e.g. "ZE1234") — for logging
 * @param activatedAt  when the session was created
 */
public record SessionActivatedEvent(
        String  accessToken,
        String  userId,
        Instant activatedAt
) {}
