package com.recurrentsolution.trading.infrastructure.persistence.run;

import com.recurrentsolution.trading.infrastructure.persistence.converter.MoneyConverter;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "run")
@Getter @Setter @NoArgsConstructor
public class RunJpaEntity {

    @Id
    private UUID id;

    @Column(name = "strategy_name", nullable = false, length = 100)
    private String strategyName;

    @Column(name = "target_instrument", nullable = false, length = 50)
    private String targetInstrument;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Column(name = "status", nullable = false, length = 50)
    private String status;

    @Column(name = "max_loss_limit", nullable = false, precision = 15, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private com.recurrentsolution.trading.domain.common.Money maxLossLimit;

    @Column(name = "lot_size", nullable = false)
    private int lotSize;

    @Column(name = "quantity_per_lot", nullable = false)
    private int quantityPerLot;

    @Column(name = "margin", precision = 15, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private com.recurrentsolution.trading.domain.common.Money margin;

    @Column(name = "realised_pnl", nullable = false, precision = 15, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private com.recurrentsolution.trading.domain.common.Money realisedPnl;

    @Column(name = "unrealised_pnl", nullable = false, precision = 15, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private com.recurrentsolution.trading.domain.common.Money unrealisedPnl;

    @Column(name = "total_charges", nullable = false, precision = 15, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private com.recurrentsolution.trading.domain.common.Money totalCharges;

    @Column(name = "entry_at")
    private Instant entryAt;

    @Column(name = "exit_at")
    private Instant exitAt;

    @Column(name = "entry_spot_price", precision = 15, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private com.recurrentsolution.trading.domain.common.Money entrySpotPrice;

    @Column(name = "exit_spot_price", precision = 15, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private com.recurrentsolution.trading.domain.common.Money exitSpotPrice;

    @Column(name = "broker_session_id")
    private UUID brokerSessionId;

    @Column(name = "config_snapshot_id")
    private UUID configSnapshotId;

    @Column(name = "config_snapshot")
    @JdbcTypeCode(SqlTypes.JSON)
    private String configSnapshot;

    @Column(name = "failure_reason", columnDefinition = "TEXT")
    private String failureReason;

    @Column(name = "recovery_attempts", nullable = false)
    private int recoveryAttempts;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "created_by", nullable = false, length = 100)
    private String createdBy;
}
