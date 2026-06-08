package com.recurrentsolution.trading.infrastructure.persistence.userstrategyconfig;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "user_strategy_config")
@Getter @Setter @NoArgsConstructor
public class UserStrategyConfigJpaEntity {

    @EmbeddedId
    private UserStrategyConfigId id;

    @Column(name = "config_json", nullable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private String configJson;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
