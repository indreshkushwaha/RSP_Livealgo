package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.common.Quote;
import com.recurrentsolution.trading.domain.pair.OptionPair;
import com.recurrentsolution.trading.domain.pair.PairStatus;
import com.recurrentsolution.trading.domain.pair.PairType;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.strategy.*;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Component
public class PhaseSpreadStrategy implements Strategy {

    public static final String NAME = "PHASE_SPREAD";

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public StrategyAction evaluate(StrategyContext context, Map<Instrument, Quote> quotes) {
        if (!(context instanceof PhaseSpreadStrategyContext ctx)) {
            return NoOpAction.INSTANCE;
        }
        if (context.status() != RunStatus.ACTIVE) {
            return NoOpAction.INSTANCE;
        }

        if (isStoplossBreached(ctx)) {
            return new SquareOffAction("Stoploss breached: " + ctx.totalPnl());
        }

        StrategyAction ceAction = evaluatePair(ctx, PairType.CE, ctx.shortCeLtp(), ctx.cePair());
        if (!(ceAction instanceof NoOpAction)) {
            return ceAction;
        }

        return evaluatePair(ctx, PairType.PE, ctx.shortPeLtp(), ctx.pePair());
    }

    private boolean isStoplossBreached(PhaseSpreadStrategyContext ctx) {
        PhaseSpreadConfig config = ctx.config();
        if (config == null || config.stoplossAmount() == null) {
            return false;
        }
        Money limit = Money.of(config.stoplossAmount());
        return ctx.totalPnl().isLessThan(limit.negate());
    }

    private StrategyAction evaluatePair(
            PhaseSpreadStrategyContext ctx,
            PairType pairType,
            Money shortLtp,
            OptionPair pair) {

        if (pair == null || pair.status() == PairStatus.FINAL_CLOSED || pair.status() == PairStatus.CLOSED) {
            return NoOpAction.INSTANCE;
        }
        if (pair.status() != PairStatus.ACTIVE) {
            return NoOpAction.INSTANCE;
        }
        if (ctx.isRollInProgress(pairType)) {
            return NoOpAction.INSTANCE;
        }
        if (shortLtp == null || !shortLtp.isPositive()) {
            return NoOpAction.INSTANCE;
        }

        PhaseSpreadConfig config = ctx.config();
        int maxAdj = config.maxAdjustments();
        int phase = pair.phase();
        List<Integer> triggers = config.triggers();
        int finalTrigger = config.finalTrigger();

        if (phase >= maxAdj - 1) {
            if (shortLtp.amount().compareTo(BigDecimal.valueOf(finalTrigger)) >= 0) {
                return new ClosePairAction(pairType, "Final trigger reached at premium " + shortLtp);
            }
            return NoOpAction.INSTANCE;
        }

        if (phase >= triggers.size()) {
            return NoOpAction.INSTANCE;
        }

        int threshold = triggers.get(phase);
        if (shortLtp.amount().compareTo(BigDecimal.valueOf(threshold)) >= 0) {
            return new RollPairAction(pairType);
        }

        return NoOpAction.INSTANCE;
    }
}
