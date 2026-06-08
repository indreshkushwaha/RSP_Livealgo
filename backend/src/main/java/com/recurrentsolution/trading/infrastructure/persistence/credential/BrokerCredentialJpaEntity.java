package com.recurrentsolution.trading.infrastructure.persistence.credential;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "broker_credential")
@Getter @Setter @NoArgsConstructor
public class BrokerCredentialJpaEntity {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, length = 100)
    private String userId;

    @Column(name = "broker_type", nullable = false, length = 50)
    private String brokerType;

    @Column(name = "api_key", nullable = false, length = 100)
    private String apiKey;

    @Column(name = "api_secret", nullable = false, length = 200)
    private String apiSecret;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
