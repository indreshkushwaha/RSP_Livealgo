package com.recurrentsolution.trading.infrastructure.persistence.userstrategyconfig;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.util.UUID;

@Embeddable
@Getter @Setter @NoArgsConstructor @EqualsAndHashCode
public class UserStrategyConfigId implements Serializable {

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "strategy_type", nullable = false, length = 50)
    private String strategyType;

    public UserStrategyConfigId(UUID userId, String strategyType) {
        this.userId = userId;
        this.strategyType = strategyType;
    }
}
