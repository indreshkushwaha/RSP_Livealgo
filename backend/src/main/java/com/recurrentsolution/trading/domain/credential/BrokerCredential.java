package com.recurrentsolution.trading.domain.credential;

import com.recurrentsolution.trading.domain.common.BrokerType;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * BrokerCredential — per-user Zerodha API key and secret stored in the database.
 *
 * <p>Plain text storage for now; encryption will be added in a future phase.</p>
 *
 * <p>At most one active credential per user per broker type is enforced by a partial
 * unique index on {@code broker_credential}.</p>
 */
public class BrokerCredential {

    private final UUID       id;
    private final String     userId;
    private final BrokerType brokerType;
    private final String     apiKey;
    private final String     apiSecret;
    private       boolean    active;
    private final Instant    createdAt;
    private       Instant    updatedAt;

    private BrokerCredential(
            UUID id,
            String userId,
            BrokerType brokerType,
            String apiKey,
            String apiSecret,
            boolean active,
            Instant createdAt,
            Instant updatedAt) {
        this.id         = Objects.requireNonNull(id);
        this.userId     = Objects.requireNonNull(userId);
        this.brokerType = Objects.requireNonNull(brokerType);
        this.apiKey     = Objects.requireNonNull(apiKey);
        this.apiSecret  = Objects.requireNonNull(apiSecret);
        this.active     = active;
        this.createdAt  = Objects.requireNonNull(createdAt);
        this.updatedAt  = Objects.requireNonNull(updatedAt);
    }

    public static BrokerCredential create(
            String userId,
            BrokerType brokerType,
            String apiKey,
            String apiSecret) {
        Instant now = Instant.now();
        return new BrokerCredential(
            UUID.randomUUID(),
            userId,
            brokerType,
            apiKey,
            apiSecret,
            true,
            now,
            now
        );
    }

    public static BrokerCredential reconstitute(
            UUID id,
            String userId,
            BrokerType brokerType,
            String apiKey,
            String apiSecret,
            boolean active,
            Instant createdAt,
            Instant updatedAt) {
        return new BrokerCredential(
            id, userId, brokerType, apiKey, apiSecret, active, createdAt, updatedAt
        );
    }

    public void deactivate() {
        this.active    = false;
        this.updatedAt = Instant.now();
    }

    public UUID       id()         { return id;         }
    public String     userId()     { return userId;     }
    public BrokerType brokerType() { return brokerType; }
    public String     apiKey()     { return apiKey;     }
    public String     apiSecret()  { return apiSecret;  }
    public boolean    active()     { return active;     }
    public Instant    createdAt()  { return createdAt;  }
    public Instant    updatedAt()  { return updatedAt;  }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BrokerCredential that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
