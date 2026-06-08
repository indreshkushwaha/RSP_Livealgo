package com.recurrentsolution.trading.infrastructure.persistence.session;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "broker_session")
@Getter @Setter @NoArgsConstructor
public class BrokerSessionJpaEntity {

    @Id
    private UUID id;

    @Column(name = "broker_name", nullable = false, length = 50)
    private String brokerName;

    @Column(name = "user_id", nullable = false, length = 100)
    private String userId;

    @Column(name = "api_key", nullable = false, length = 100)
    private String apiKey;

    @Column(name = "access_token", nullable = false, length = 500)
    private String accessToken;

    @Column(name = "public_token", length = 500)
    private String publicToken;

    @Column(name = "broker_user_id", length = 100)
    private String brokerUserId;

    @Column(name = "broker_username", length = 200)
    private String brokerUsername;

    @Column(name = "is_active", nullable = false)
    private boolean isActive;

    @Column(name = "token_expiry", nullable = false)
    private Instant tokenExpiry;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
