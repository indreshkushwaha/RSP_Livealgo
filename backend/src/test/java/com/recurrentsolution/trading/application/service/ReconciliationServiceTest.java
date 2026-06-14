package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.application.port.BrokerSessionRepository;
import com.recurrentsolution.trading.application.port.RunRepository;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.leg.LegStatus;
import com.recurrentsolution.trading.domain.leg.OptionType;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.order.BrokerOrderStatus;
import com.recurrentsolution.trading.domain.order.OrderType;
import com.recurrentsolution.trading.domain.order.ProductType;
import com.recurrentsolution.trading.domain.common.TransactionSide;
import com.recurrentsolution.trading.domain.reconciliation.BrokerOrderSnapshot;
import com.recurrentsolution.trading.domain.reconciliation.BrokerPosition;
import com.recurrentsolution.trading.domain.reconciliation.BrokerStateSnapshot;
import com.recurrentsolution.trading.domain.reconciliation.ReconciliationResult;
import com.recurrentsolution.trading.domain.reconciliation.RunAggregateSnapshot;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfigDefaults;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
@DisplayName("ReconciliationService")
class ReconciliationServiceTest {

    @Mock private RunRepository runRepository;
    @Mock private BrokerSessionRepository sessionRepository;
    @Mock private ApplicationEventPublisher eventPublisher;

    private ReconciliationService service;

    @BeforeEach
    void setUp() {
        service = new ReconciliationService(runRepository, sessionRepository, eventPublisher);
    }

    @Test
    @DisplayName("reconcile returns MATCHED when positions and orders align")
    void reconcileMatched() {
        UUID runId = UUID.randomUUID();
        Instrument ce = Instrument.of(100L, "SENSEX2661175400CE", "BFO");
        Leg leg = Leg.create(runId, 1, ce, OptionType.CE, false, 20,
                Money.of("5400"), LocalDate.of(2026, 6, 12));
        leg.recordEntryOrderPlaced(UUID.randomUUID());
        leg.recordEntryFilled(Money.of("50"), Instant.now());

        Run run = sampleRun(runId);
        BrokerOrder order = BrokerOrder.reconstitute(
                UUID.randomUUID(), runId, leg.id(), "broker-1",
                ce, OrderType.MARKET, ProductType.NRML, TransactionSide.SELL,
                20, null, true, false,
                20, 0, 0, Money.of("50"),
                BrokerOrderStatus.COMPLETE, null,
                Instant.now(), Instant.now(), Instant.now(),
                Instant.now(), Instant.now());

        RunAggregateSnapshot aggregate = new RunAggregateSnapshot(run, null, List.of(leg), List.of(order));
        BrokerStateSnapshot broker = new BrokerStateSnapshot(
                List.of(new BrokerPosition(100L, ce.tradingSymbol(), "SELL", 20, "NRML")),
                List.of(new BrokerOrderSnapshot(
                        "broker-1", null, ce, "COMPLETE", 20, Money.of("50"), null, false)),
                Instant.now());

        ReconciliationResult result = service.reconcile(aggregate, broker);

        assertThat(result.isMatched()).isTrue();
    }

    @Test
    @DisplayName("reconcile detects POSITION_MISSING when broker is flat but leg is ACTIVE")
    void reconcilePositionMissing() {
        UUID runId = UUID.randomUUID();
        Instrument ce = Instrument.of(100L, "SENSEX2661175400CE", "BFO");
        Leg leg = Leg.create(runId, 1, ce, OptionType.CE, false, 20,
                Money.of("5400"), LocalDate.of(2026, 6, 12));
        leg.recordEntryOrderPlaced(UUID.randomUUID());
        leg.recordEntryFilled(Money.of("50"), Instant.now());

        RunAggregateSnapshot aggregate = new RunAggregateSnapshot(
                sampleRun(runId), null, List.of(leg), List.of());
        BrokerStateSnapshot broker = new BrokerStateSnapshot(List.of(), List.of(), Instant.now());

        ReconciliationResult result = service.reconcile(aggregate, broker);

        assertThat(result.isMatched()).isFalse();
        assertThat(result.mismatches()).isNotEmpty();
    }

    private static Run sampleRun(UUID runId) {
        return Run.reconstitute(
                runId, "SHORT_STRADDLE", "SENSEX", LocalDate.of(2026, 6, 12),
                Money.of("10000"), 1, 20,
                RunStatus.ACTIVE,
                Money.ZERO, Money.ZERO, Money.ZERO,
                Instant.now(), null, Money.ZERO, null,
                null, null, 0,
                1L, Instant.now(), Instant.now(), "test-user",
                UUID.randomUUID(), PhaseSpreadConfigDefaults.platformDefault());
    }
}
