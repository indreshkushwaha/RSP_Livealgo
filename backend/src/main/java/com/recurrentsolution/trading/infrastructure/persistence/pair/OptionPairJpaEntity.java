package com.recurrentsolution.trading.infrastructure.persistence.pair;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "option_pair")
@Getter @Setter @NoArgsConstructor
public class OptionPairJpaEntity {

    @Id
    private UUID id;

    @Column(name = "run_id", nullable = false)
    private UUID runId;

    @Column(name = "pair_type", nullable = false, length = 10)
    private String pairType;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "phase", nullable = false)
    private int phase;

    @Column(name = "short_leg_id", nullable = false)
    private UUID shortLegId;

    @Column(name = "long_leg_id", nullable = false)
    private UUID longLegId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
