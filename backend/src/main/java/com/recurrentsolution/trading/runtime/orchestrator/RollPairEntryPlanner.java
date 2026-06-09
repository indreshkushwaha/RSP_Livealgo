package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.pair.OptionPair;
import com.recurrentsolution.trading.domain.pair.PairRole;
import com.recurrentsolution.trading.domain.pair.PairType;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.strategy.EnterSpreadAction;
import com.recurrentsolution.trading.domain.strategy.PairLegSelection;
import com.recurrentsolution.trading.domain.strategy.SpreadLegSelection.ResolvedLeg;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Plans a single-pair roll: two new legs and hedge-first order sequence.
 */
@Component
public class RollPairEntryPlanner {

    public record Plan(
            List<Leg> newLegs,
            List<EnterSpreadAction.LegDefinition> orderSequence
    ) {}

    public Plan plan(Run run, OptionPair pair, PairLegSelection selection, int nextLegNumber) {
        UUID pairId = pair.id();
        int quantity = run.totalQuantity();
        LocalDate expiry = run.expiryDate();

        Leg longLeg = createLeg(run, nextLegNumber, selection.longLeg(), pairId, PairRole.LONG, quantity, expiry);
        Leg shortLeg = createLeg(run, nextLegNumber + 1, selection.shortLeg(), pairId, PairRole.SHORT, quantity, expiry);

        List<EnterSpreadAction.LegDefinition> orderSequence = List.of(
                toDefinition(longLeg),
                toDefinition(shortLeg)
        );

        return new Plan(List.of(longLeg, shortLeg), orderSequence);
    }

    private Leg createLeg(
            Run run,
            int legNumber,
            ResolvedLeg resolved,
            UUID pairId,
            PairRole pairRole,
            int quantity,
            LocalDate expiry) {
        return Leg.create(
                run.id(),
                legNumber,
                resolved.instrument(),
                resolved.optionType(),
                resolved.isBuy(),
                quantity,
                resolved.strike(),
                expiry,
                pairId,
                pairRole
        );
    }

    private EnterSpreadAction.LegDefinition toDefinition(Leg leg) {
        return new EnterSpreadAction.LegDefinition(
                leg.instrument(),
                leg.optionType(),
                leg.isBuy(),
                leg.quantity(),
                leg.strikePrice(),
                leg.expiryDate()
        );
    }
}
