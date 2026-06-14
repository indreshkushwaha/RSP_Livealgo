package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.leg.OptionType;
import com.recurrentsolution.trading.domain.reconciliation.BrokerPosition;
import com.recurrentsolution.trading.domain.reconciliation.MismatchType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PositionComparator")
class PositionComparatorTest {

    private final PositionComparator comparator = new PositionComparator();

    @Test
    @DisplayName("matched when token side and quantity align")
    void matched() {
        UUID runId = UUID.randomUUID();
        Instrument ce = Instrument.of(100L, "SENSEX2661175400CE", "BFO");
        Leg leg = Leg.create(runId, 1, ce, OptionType.CE, false, 20,
                Money.of("5400"), LocalDate.of(2026, 6, 12));
        leg.recordEntryOrderPlaced(UUID.randomUUID());
        leg.recordEntryFilled(Money.of("50"), Instant.now());

        var mismatches = comparator.compare(
                List.of(leg),
                List.of(new BrokerPosition(100L, ce.tradingSymbol(), "SELL", 20, "NRML")));

        assertThat(mismatches).isEmpty();
    }

    @Test
    @DisplayName("crash before broker call — PENDING leg with no broker position matches")
    void crashBeforeBrokerCall() {
        UUID runId = UUID.randomUUID();
        Instrument ce = Instrument.of(100L, "SENSEX2661175400CE", "BFO");
        Leg leg = Leg.create(runId, 1, ce, OptionType.CE, false, 20,
                Money.of("5400"), LocalDate.of(2026, 6, 12));

        var mismatches = comparator.compare(List.of(leg), List.of());

        assertThat(mismatches).isEmpty();
    }

    @Test
    @DisplayName("EXTRA_POSITION when broker has position but leg is PENDING")
    void extraPosition() {
        UUID runId = UUID.randomUUID();
        Instrument ce = Instrument.of(100L, "SENSEX2661175400CE", "BFO");
        Leg leg = Leg.create(runId, 1, ce, OptionType.CE, false, 20,
                Money.of("5400"), LocalDate.of(2026, 6, 12));

        var mismatches = comparator.compare(
                List.of(leg),
                List.of(new BrokerPosition(100L, ce.tradingSymbol(), "SELL", 20, "NRML")));

        assertThat(mismatches).anyMatch(m -> m.type() == MismatchType.EXTRA_POSITION);
    }
}
