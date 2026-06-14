package com.recurrentsolution.trading.infrastructure.persistence.order;

import com.recurrentsolution.trading.infrastructure.persistence.converter.MoneyConverter;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "broker_order")
@Getter @Setter @NoArgsConstructor
public class BrokerOrderJpaEntity {

    @Id
    private UUID id;

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @Column(name = "run_id", nullable = false)
    private UUID runId;

    @Column(name = "leg_id", nullable = false)
    private UUID legId;

    @Column(name = "broker_order_id", length = 50)
    private String brokerOrderId;

    @Column(name = "trading_symbol", nullable = false, length = 50)
    private String tradingSymbol;

    @Column(name = "exchange", nullable = false, length = 20)
    private String exchange;

    // Denormalised from instrument for query efficiency
    @Column(name = "instrument_token")
    private long instrumentToken;

    @Column(name = "order_type", nullable = false, length = 10)
    private String orderType;

    @Column(name = "product_type", nullable = false, length = 10)
    private String productType;

    @Column(name = "transaction_type", nullable = false, length = 4)
    private String transactionType;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "filled_quantity", nullable = false)
    private int filledQuantity;

    @Column(name = "pending_quantity", nullable = false)
    private int pendingQuantity;

    @Column(name = "cancelled_quantity", nullable = false)
    private int cancelledQuantity;

    @Column(name = "price", precision = 15, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private com.recurrentsolution.trading.domain.common.Money limitPrice;

    @Column(name = "average_price", precision = 15, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private com.recurrentsolution.trading.domain.common.Money averagePrice;

    @Column(name = "order_status", nullable = false, length = 30)
    private String orderStatus;

    @Column(name = "is_entry_order", nullable = false)
    private boolean isEntryOrder;

    @Column(name = "is_exit_order", nullable = false)
    private boolean isExitOrder;

    @Column(name = "status_message", columnDefinition = "TEXT")
    private String statusMessage;

    @Column(name = "placed_at")
    private Instant placedAt;

    @Column(name = "broker_timestamp")
    private Instant brokerTimestamp;

    @Column(name = "filled_at")
    private Instant filledAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
