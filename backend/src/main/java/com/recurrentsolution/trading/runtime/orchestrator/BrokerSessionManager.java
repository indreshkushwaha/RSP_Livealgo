package com.recurrentsolution.trading.runtime.orchestrator;

import com.zerodhatech.kiteconnect.KiteConnect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * BrokerSessionManager — in-memory registry of authenticated Kite REST clients per user.
 *
 * <p>Clients are registered after a successful OAuth callback and on startup recovery.
 * {@link com.recurrentsolution.trading.infrastructure.broker.KiteBrokerClient} obtains
 * clients exclusively from this manager — it never reads API keys or access tokens from
 * environment variables or the database directly.</p>
 */
@Component
public class BrokerSessionManager {

    private static final Logger log = LoggerFactory.getLogger(BrokerSessionManager.class);

    private final Map<String, BrokerClientContext> clients = new ConcurrentHashMap<>();

    /**
     * Register (or replace) the in-memory Kite client for a platform user.
     */
    public void registerClient(
            String userId,
            String brokerAccountId,
            String accessToken,
            String publicToken,
            String apiKey,
            Instant expiryTime) {

        KiteConnect kite = new KiteConnect(apiKey);
        kite.setAccessToken(accessToken);
        if (publicToken != null && !publicToken.isBlank()) {
            kite.setPublicToken(publicToken);
        }

        BrokerClientContext context = new BrokerClientContext(
            userId,
            brokerAccountId,
            kite,
            expiryTime
        );

        clients.put(userId, context);
        log.info("BrokerSessionManager: registered client for userId=[{}] brokerAccountId=[{}] expiry=[{}]",
                userId, brokerAccountId, expiryTime);
    }

    public Optional<BrokerClientContext> getClient(String userId) {
        return Optional.ofNullable(clients.get(userId));
    }

    public void removeClient(String userId) {
        BrokerClientContext removed = clients.remove(userId);
        if (removed != null) {
            log.info("BrokerSessionManager: removed client for userId=[{}]", userId);
        }
    }

    public boolean containsClient(String userId) {
        BrokerClientContext ctx = clients.get(userId);
        return ctx != null && ctx.isUsable();
    }

    public Collection<BrokerClientContext> allClients() {
        return clients.values();
    }
}
