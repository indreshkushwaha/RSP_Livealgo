package com.recurrentsolution.trading.domain.session;

import com.recurrentsolution.trading.domain.common.BrokerName;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * BrokerSession — represents a live Kite OAuth login session.
 *
 * <h2>Session lifecycle</h2>
 * <pre>
 *   (POST /v1/broker/login)
 *         │
 *         ▼
 *   BrokerSession [is_active=true]
 *         │
 *         │ (06:00 IST next morning)
 *         ▼
 *   expired → [is_active set to false by scheduler]
 * </pre>
 *
 * <h2>Single active session constraint</h2>
 * At most ONE {@code BrokerSession} may have {@code isActive=true} at any time.
 * This is enforced by:
 * <ol>
 *   <li>A partial unique index on the {@code broker_session} table
 *       ({@code V2__create_broker_session.sql})</li>
 *   <li>The {@code BrokerSessionRepository.deactivateAllSessions()} call
 *       in the login use case, which deactivates any existing session
 *       before a new one is created</li>
 * </ol>
 *
 * <h2>Expiry check</h2>
 * Kite tokens expire at 06:00 IST the following morning (00:30 UTC).
 * {@link #isExpired()} compares against the current UTC time, so no
 * timezone conversion is needed in calling code.
 *
 * <h2>Architecture note</h2>
 * Pure Java domain object — ZERO Spring/JPA annotations.
 */
public class BrokerSession {

    // ── Identity ──────────────────────────────────────────────────────────
    private final UUID       id;
    /** Platform user identifier (matches X-User-Id header). */
    private final String     userId;
    private final BrokerName brokerName;

    // ── Kite OAuth credentials ────────────────────────────────────────────
    private final String apiKey;
    private       String accessToken;
    private       String publicToken;   // may be null (not all endpoints require it)

    // ── User identity ─────────────────────────────────────────────────────
    private final String brokerUserId;
    private final String brokerUsername;

    // ── Lifecycle ─────────────────────────────────────────────────────────
    private boolean isActive;
    private final Instant tokenExpiry;

    // ── Audit ─────────────────────────────────────────────────────────────
    private final Instant createdAt;
    private Instant       updatedAt;

    // ── Private constructor ───────────────────────────────────────────────
    private BrokerSession(
            UUID id,
            String userId,
            BrokerName brokerName,
            String apiKey,
            String accessToken,
            String publicToken,
            String brokerUserId,
            String brokerUsername,
            boolean isActive,
            Instant tokenExpiry,
            Instant createdAt,
            Instant updatedAt) {
        this.id             = Objects.requireNonNull(id);
        this.userId         = Objects.requireNonNull(userId);
        this.brokerName     = Objects.requireNonNull(brokerName);
        this.apiKey         = Objects.requireNonNull(apiKey);
        this.accessToken    = Objects.requireNonNull(accessToken);
        this.publicToken    = publicToken;
        this.brokerUserId   = brokerUserId;
        this.brokerUsername = brokerUsername;
        this.isActive       = isActive;
        this.tokenExpiry    = Objects.requireNonNull(tokenExpiry);
        this.createdAt      = Objects.requireNonNull(createdAt);
        this.updatedAt      = Objects.requireNonNull(updatedAt);
    }

    // ── Factory: create a new session ────────────────────────────────────

    /**
     * Create a new active broker session after a successful Kite OAuth login.
     *
     * @param brokerName     which broker (currently only ZERODHA)
     * @param apiKey         the Kite API key used for this session
     * @param accessToken    the Kite-generated access token
     * @param publicToken    optional public token (used for quote access)
     * @param brokerUserId   Kite user ID (e.g. "ZE1234")
     * @param brokerUsername display name from Kite user profile
     * @param tokenExpiry    when this token expires (typically 06:00 IST next day = 00:30 UTC)
     */
    public static BrokerSession create(
            String userId,
            BrokerName brokerName,
            String apiKey,
            String accessToken,
            String publicToken,
            String brokerUserId,
            String brokerUsername,
            Instant tokenExpiry) {
        Instant now = Instant.now();
        return new BrokerSession(
            UUID.randomUUID(),
            userId,
            brokerName,
            apiKey,
            accessToken,
            publicToken,
            brokerUserId,
            brokerUsername,
            true,
            tokenExpiry,
            now,
            now
        );
    }

    /**
     * Reconstitute a BrokerSession from persistent storage. Called only by the JPA adapter.
     */
    public static BrokerSession reconstitute(
            UUID id,
            String userId,
            BrokerName brokerName,
            String apiKey,
            String accessToken,
            String publicToken,
            String brokerUserId,
            String brokerUsername,
            boolean isActive,
            Instant tokenExpiry,
            Instant createdAt,
            Instant updatedAt) {
        return new BrokerSession(id, userId, brokerName, apiKey, accessToken, publicToken,
                brokerUserId, brokerUsername, isActive, tokenExpiry, createdAt, updatedAt);
    }

    // ── Business methods ──────────────────────────────────────────────────

    /**
     * Deactivate this session. Called when:
     * <ul>
     *   <li>A new login occurs (old session replaced)</li>
     *   <li>The scheduled expiry job detects the token has expired</li>
     *   <li>A broker API call returns an authentication error</li>
     * </ul>
     */
    public void deactivate() {
        this.isActive  = false;
        this.updatedAt = Instant.now();
    }

    /**
     * Refresh the access token.
     * Some brokers allow token refresh without a full re-login.
     * Kite does not currently support this, but the method is here for future use.
     */
    public void refreshToken(String newAccessToken) {
        this.accessToken = Objects.requireNonNull(newAccessToken);
        this.updatedAt   = Instant.now();
    }

    // ── Predicates ────────────────────────────────────────────────────────

    /** Returns true if the token expiry time has passed. */
    public boolean isExpired() {
        return Instant.now().isAfter(tokenExpiry);
    }

    /**
     * Returns true if the session is active AND the token has not expired.
     * This is the correct check to make before using the session for broker calls.
     */
    public boolean isUsable() {
        return isActive && !isExpired();
    }

    /**
     * Reassign this session to a different platform user (e.g. after account migration
     * or when OAuth was completed under a stale user id).
     */
    public BrokerSession reassignToUser(String newUserId) {
        Objects.requireNonNull(newUserId, "newUserId must not be null");
        if (newUserId.equals(this.userId)) {
            return this;
        }
        return reconstitute(
            id,
            newUserId,
            brokerName,
            apiKey,
            accessToken,
            publicToken,
            brokerUserId,
            brokerUsername,
            isActive,
            tokenExpiry,
            createdAt,
            Instant.now()
        );
    }

    // ── Getters ───────────────────────────────────────────────────────────

    public UUID       id()             { return id;             }
    public String     userId()         { return userId;         }
    public BrokerName brokerName()     { return brokerName;     }
    public String     apiKey()         { return apiKey;         }
    public String     accessToken()    { return accessToken;    }
    public String     publicToken()    { return publicToken;    }
    public String     brokerUserId()   { return brokerUserId;   }
    public String     brokerUsername() { return brokerUsername; }
    public boolean    isActive()       { return isActive;       }
    public Instant    tokenExpiry()    { return tokenExpiry;    }
    public Instant    createdAt()      { return createdAt;      }
    public Instant    updatedAt()      { return updatedAt;      }

    // ── Object contract ───────────────────────────────────────────────────

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BrokerSession that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "BrokerSession{id=" + id + " broker=" + brokerName
               + " user=" + brokerUserId + " active=" + isActive
               + " expiry=" + tokenExpiry + "}";
    }
}
