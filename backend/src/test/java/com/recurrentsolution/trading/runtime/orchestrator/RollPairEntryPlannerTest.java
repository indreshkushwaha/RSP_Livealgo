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
import com.recurrentsolution.trading.domain.strategy.PairLegSelection;
import com.recurrentsolution.trading.domain.strategy.SpreadLegSelection.ResolvedLeg;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfigDefaults;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RollPairEntryPlanner")
class RollPairEntryPlannerTest {

    private final RollPairEntryPlanner planner = new RollPairEntryPlanner();

    @Test
    @DisplayName("produces two legs with hedge-first order sequence")
    void plansRoll() {
        Run run = Run.createScheduled(
                "PHASE_SPREAD", "SENSEX", LocalDate.of(2026, 6, 12),
                Money.of("10000"), 1, 20,
                UUID.randomUUID(), PhaseSpreadConfigDefaults.platformDefault(),
                "test-user"
        );

        UUID shortId = UUID.randomUUID();
        UUID longId = UUID.randomUUID();
        OptionPair pair = OptionPair.reconstitute(
                UUID.randomUUID(), run.id(), PairType.CE, com.recurrentsolution.trading.domain.pair.PairStatus.ACTIVE,
                1, shortId, longId, java.time.Instant.now(), java.time.Instant.now());

        PairLegSelection selection = new PairLegSelection(
                resolved("SENSEX2560979000CE", 79000, OptionType.CE, false),
                resolved("SENSEX2560979300CE", 79300, OptionType.CE, true)
        );

        RollPairEntryPlanner.Plan plan = planner.plan(run, pair, selection, 5);

        assertThat(plan.newLegs()).hasSize(2);
        assertThat(plan.orderSequence()).hasSize(2);
        assertThat(plan.orderSequence().get(0).isBuy()).isTrue();
        assertThat(plan.orderSequence().get(1).isBuy()).isFalse();

        Leg longLeg = plan.newLegs().get(0);
        Leg shortLeg = plan.newLegs().get(1);
        assertThat(longLeg.legNumber()).isEqualTo(5);
        assertThat(shortLeg.legNumber()).isEqualTo(6);
        assertThat(longLeg.pairId()).isEqualTo(pair.id());
        assertThat(shortLeg.pairRole()).isEqualTo(PairRole.SHORT);
    }

    private static ResolvedLeg resolved(String symbol, int strike, OptionType type, boolean isBuy) {
        return new ResolvedLeg(
                Instrument.of(strike, symbol, "BFO"),
                Money.of(strike),
                type,
                isBuy
        );
    }
}
