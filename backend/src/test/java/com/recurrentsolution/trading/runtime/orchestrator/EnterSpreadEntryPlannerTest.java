package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.leg.OptionType;
import com.recurrentsolution.trading.domain.pair.OptionPair;
import com.recurrentsolution.trading.domain.pair.PairRole;
import com.recurrentsolution.trading.domain.pair.PairType;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.strategy.EnterSpreadAction;
import com.recurrentsolution.trading.domain.strategy.SpreadLegSelection;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfigDefaults;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("EnterSpreadEntryPlanner")
class EnterSpreadEntryPlannerTest {

    private final EnterSpreadEntryPlanner planner = new EnterSpreadEntryPlanner();

    @Test
    @DisplayName("produces 2 pairs, 4 legs, hedge-first order sequence")
    void plansEntry() {
        LocalDate expiry = LocalDate.of(2026, 6, 12);
        Run run = Run.createScheduled(
                "PHASE_SPREAD", "SENSEX", expiry,
                Money.of("10000"), 1, 20,
                UUID.randomUUID(), PhaseSpreadConfigDefaults.platformDefault(),
                "test-user"
        );

        SpreadLegSelection selection = new SpreadLegSelection(
                resolved("SENSEX2560979000CE", 79000, OptionType.CE, false),
                resolved("SENSEX2560980000CE", 80000, OptionType.CE, true),
                resolved("SENSEX2560979000PE", 79000, OptionType.PE, false),
                resolved("SENSEX2560976000PE", 76000, OptionType.PE, true)
        );

        EnterSpreadEntryPlanner.Plan plan = planner.plan(run, selection);

        assertThat(plan.pairs()).hasSize(2);
        assertThat(plan.legs()).hasSize(4);
        assertThat(plan.orderSequence()).hasSize(4);

        OptionPair cePair = plan.pairs().stream()
                .filter(p -> p.pairType() == PairType.CE).findFirst().orElseThrow();
        OptionPair pePair = plan.pairs().stream()
                .filter(p -> p.pairType() == PairType.PE).findFirst().orElseThrow();

        Leg longCe = plan.legs().stream()
                .filter(l -> l.pairRole() == PairRole.LONG && l.optionType() == OptionType.CE)
                .findFirst().orElseThrow();
        Leg shortCe = plan.legs().stream()
                .filter(l -> l.pairRole() == PairRole.SHORT && l.optionType() == OptionType.CE)
                .findFirst().orElseThrow();

        assertThat(longCe.pairId()).isEqualTo(cePair.id());
        assertThat(shortCe.pairId()).isEqualTo(cePair.id());
        assertThat(cePair.shortLegId()).isEqualTo(shortCe.id());
        assertThat(cePair.longLegId()).isEqualTo(longCe.id());
        assertThat(pePair.pairType()).isEqualTo(PairType.PE);

        List<EnterSpreadAction.LegDefinition> order = plan.orderSequence();
        assertThat(order.get(0).isBuy()).isTrue();
        assertThat(order.get(0).optionType()).isEqualTo(OptionType.CE);
        assertThat(order.get(1).isBuy()).isTrue();
        assertThat(order.get(1).optionType()).isEqualTo(OptionType.PE);
        assertThat(order.get(2).isBuy()).isFalse();
        assertThat(order.get(2).optionType()).isEqualTo(OptionType.CE);
        assertThat(order.get(3).isBuy()).isFalse();
        assertThat(order.get(3).optionType()).isEqualTo(OptionType.PE);

        assertThat(plan.legs().stream().map(Leg::quantity)).containsOnly(20);
    }

    private static SpreadLegSelection.ResolvedLeg resolved(
            String symbol, int strike, OptionType type, boolean isBuy) {
        return new SpreadLegSelection.ResolvedLeg(
                Instrument.of(strike, symbol, "BFO"),
                Money.of(strike),
                type,
                isBuy
        );
    }
}
