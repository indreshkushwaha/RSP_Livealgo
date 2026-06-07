package com.recurrentsolution.trading.infrastructure.persistence.run;

import com.recurrentsolution.trading.infrastructure.persistence.converter.MoneyConverter;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "run_state")
@Getter @Setter @NoArgsConstructor
public class RunStateJpaEntity {

    @Id
    private UUID id;

    @Column(name = "run_id", nullable = false)
    private UUID runId;

    @Column(name = "from_status", length = 50)
    private String fromStatus;

    @Column(name = "to_status", nullable = false, length = 50)
    private String toStatus;

    @Column(name = "transitioned_at", nullable = false)
    private Instant transitionedAt;

    @Column(name = "trigger_source", nullable = false, length = 100)
    private String triggerSource;

    @Column(name = "context_note", columnDefinition = "TEXT")
    private String contextNote;

    @Column(name = "pnl_at_transition", precision = 15, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private com.recurrentsolution.trading.domain.common.Money pnlAtTransition;
}
