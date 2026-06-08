package com.recurrentsolution.trading.infrastructure.persistence.strategydef;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "strategy_definition")
@Getter @Setter @NoArgsConstructor
public class StrategyDefinitionJpaEntity {

    @Id
    @Column(name = "strategy_type", nullable = false, length = 50)
    private String strategyType;

    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "config_json", nullable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private String configJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
