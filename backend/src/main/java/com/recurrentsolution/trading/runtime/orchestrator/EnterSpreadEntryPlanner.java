package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.pair.OptionPair;
import com.recurrentsolution.trading.domain.pair.PairRole;
import com.recurrentsolution.trading.domain.pair.PairType;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.strategy.EnterSpreadAction;
import com.recurrentsolution.trading.domain.strategy.SpreadLegSelection;
import com.recurrentsolution.trading.domain.strategy.SpreadLegSelection.ResolvedLeg;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Converts a {@link SpreadLegSelection} into option pairs, legs, and hedge-first order sequence.
 */
@Component
public class EnterSpreadEntryPlanner {

    public record Plan(
            List<OptionPair> pairs,
            List<Leg> legs,
            List<EnterSpreadAction.LegDefinition> orderSequence
    ) {}

    public Plan plan(Run run, SpreadLegSelection selection) {
        UUID cePairId = UUID.randomUUID();
        UUID pePairId = UUID.randomUUID();
        int quantity = run.totalQuantity();
        LocalDate expiry = run.expiryDate();

        Leg longCe = createLeg(run, 1, selection.longCe(), cePairId, PairRole.LONG, quantity, expiry);
        Leg longPe = createLeg(run, 2, selection.longPe(), pePairId, PairRole.LONG, quantity, expiry);
        Leg shortCe = createLeg(run, 3, selection.shortCe(), cePairId, PairRole.SHORT, quantity, expiry);
        Leg shortPe = createLeg(run, 4, selection.shortPe(), pePairId, PairRole.SHORT, quantity, expiry);

        OptionPair cePair = OptionPair.withId(cePairId, run.id(), PairType.CE, shortCe.id(), longCe.id());
        OptionPair pePair = OptionPair.withId(pePairId, run.id(), PairType.PE, shortPe.id(), longPe.id());

        List<EnterSpreadAction.LegDefinition> orderSequence = List.of(
                toDefinition(longCe),
                toDefinition(longPe),
                toDefinition(shortCe),
                toDefinition(shortPe)
        );

        return new Plan(
                List.of(cePair, pePair),
                List.of(longCe, longPe, shortCe, shortPe),
                orderSequence
        );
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
