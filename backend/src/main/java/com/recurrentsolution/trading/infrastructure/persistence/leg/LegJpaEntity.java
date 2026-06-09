package com.recurrentsolution.trading.infrastructure.persistence.leg;

import com.recurrentsolution.trading.infrastructure.persistence.converter.MoneyConverter;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "leg")
@Getter @Setter @NoArgsConstructor
public class LegJpaEntity {

    @Id
    private UUID id;

    @Column(name = "run_id", nullable = false)
    private UUID runId;

    @Column(name = "leg_number", nullable = false)
    private int legNumber;

    @Column(name = "instrument_token", nullable = false)
    private long instrumentToken;

    @Column(name = "trading_symbol", nullable = false, length = 50)
    private String tradingSymbol;

    @Column(name = "exchange", nullable = false, length = 20)
    private String exchange;

    @Column(name = "option_type", nullable = false, length = 2)
    private String optionType;

    @Column(name = "strike_price", nullable = false, precision = 10, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private com.recurrentsolution.trading.domain.common.Money strikePrice;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Column(name = "pair_id")
    private UUID pairId;

    @Column(name = "pair_role", length = 10)
    private String pairRole;

    @Column(name = "side", nullable = false, length = 4)
    private String side;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "entry_order_id")
    private UUID entryOrderId;

    @Column(name = "entry_price", precision = 15, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private com.recurrentsolution.trading.domain.common.Money entryPrice;

    @Column(name = "entry_at")
    private Instant entryAt;

    @Column(name = "exit_order_id")
    private UUID exitOrderId;

    @Column(name = "exit_price", precision = 15, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private com.recurrentsolution.trading.domain.common.Money exitPrice;

    @Column(name = "exit_at")
    private Instant exitAt;

    @Column(name = "leg_pnl", precision = 15, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private com.recurrentsolution.trading.domain.common.Money legPnl;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
