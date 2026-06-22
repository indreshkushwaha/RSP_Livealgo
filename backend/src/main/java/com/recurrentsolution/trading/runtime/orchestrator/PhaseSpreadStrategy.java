package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.common.Quote;
import com.recurrentsolution.trading.domain.pair.OptionPair;
import com.recurrentsolution.trading.domain.pair.PairStatus;
import com.recurrentsolution.trading.domain.pair.PairType;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.strategy.*;
import com.recurrentsolution.trading.domain.strategy.StrategyNames;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * PHASE_SPREAD tick evaluation with cross-side rolls:
 * CE premium triggers roll on PE legs (ce_pair.phase++); PE premium rolls CE legs (pe_pair.phase++).
 */
@Component
public class PhaseSpreadStrategy implements Strategy {

    public static final String NAME = StrategyNames.PHASE_SPREAD;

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

        if (isTargetProfitReached(ctx)) {
            return new SquareOffAction("Target profit reached: " + ctx.totalPnl());
        }

        StrategyAction cePremiumAction = evaluateCePremiumPath(ctx);
        if (!(cePremiumAction instanceof NoOpAction)) {
            return cePremiumAction;
        }

        return evaluatePePremiumPath(ctx);
    }

    private boolean isStoplossBreached(PhaseSpreadStrategyContext ctx) {
        PhaseSpreadConfig config = ctx.config();
        if (config == null || config.stoplossAmount() == null) {
            return false;
        }
        Money limit = Money.of(config.stoplossAmount());
        return ctx.totalPnl().isLessThan(limit.negate());
    }

    private boolean isTargetProfitReached(PhaseSpreadStrategyContext ctx) {
        PhaseSpreadConfig config = ctx.config();
        if (config == null || config.targetProfitAmount() == null) {
            return false;
        }
        Money target = Money.of(config.targetProfitAmount());
        if (!target.isPositive()) {
            return false;
        }
        return ctx.totalPnl().isGreaterThanOrEqualTo(target);
    }

    /** CE short LTP: final-close CE pair; roll PE pair using ce_pair.phase for thresholds. */
    private StrategyAction evaluateCePremiumPath(PhaseSpreadStrategyContext ctx) {
        Money shortCeLtp = ctx.shortCeLtp();
        if (shortCeLtp == null || !shortCeLtp.isPositive()) {
            return NoOpAction.INSTANCE;
        }

        OptionPair cePair = ctx.cePair();
        OptionPair pePair = ctx.pePair();
        if (cePair == null) {
            return NoOpAction.INSTANCE;
        }

        PhaseSpreadConfig config = ctx.config();
        int maxAdj = config.maxAdjustments();
        int cePhase = cePair.phase();
        int finalTrigger = config.finalTrigger();

        if (cePair.status() == PairStatus.ACTIVE && cePhase >= maxAdj - 1) {
            if (shortCeLtp.amount().compareTo(BigDecimal.valueOf(finalTrigger)) >= 0) {
                return new ClosePairAction(PairType.CE, "Final trigger reached at premium " + shortCeLtp);
            }
            return NoOpAction.INSTANCE;
        }

        if (pePair == null || pePair.status() != PairStatus.ACTIVE) {
            return NoOpAction.INSTANCE;
        }
        if (ctx.isRollInProgress(PairType.PE)) {
            return NoOpAction.INSTANCE;
        }
        if (cePhase >= maxAdj - 1) {
            return NoOpAction.INSTANCE;
        }

        List<Integer> triggers = config.triggers();
        if (cePhase >= triggers.size()) {
            return NoOpAction.INSTANCE;
        }

        int threshold = triggers.get(cePhase);
        if (shortCeLtp.amount().compareTo(BigDecimal.valueOf(threshold)) >= 0) {
            return new RollPairAction(PairType.PE);
        }

        return NoOpAction.INSTANCE;
    }

    /** PE short LTP: final-close PE pair; roll CE pair using pe_pair.phase for thresholds. */
    private StrategyAction evaluatePePremiumPath(PhaseSpreadStrategyContext ctx) {
        Money shortPeLtp = ctx.shortPeLtp();
        if (shortPeLtp == null || !shortPeLtp.isPositive()) {
            return NoOpAction.INSTANCE;
        }

        OptionPair pePair = ctx.pePair();
        OptionPair cePair = ctx.cePair();
        if (pePair == null) {
            return NoOpAction.INSTANCE;
        }

        PhaseSpreadConfig config = ctx.config();
        int maxAdj = config.maxAdjustments();
        int pePhase = pePair.phase();
        int finalTrigger = config.finalTrigger();

        if (pePair.status() == PairStatus.ACTIVE && pePhase >= maxAdj - 1) {
            if (shortPeLtp.amount().compareTo(BigDecimal.valueOf(finalTrigger)) >= 0) {
                return new ClosePairAction(PairType.PE, "Final trigger reached at premium " + shortPeLtp);
            }
            return NoOpAction.INSTANCE;
        }

        if (cePair == null || cePair.status() != PairStatus.ACTIVE) {
            return NoOpAction.INSTANCE;
        }
        if (ctx.isRollInProgress(PairType.CE)) {
            return NoOpAction.INSTANCE;
        }
        if (pePhase >= maxAdj - 1) {
            return NoOpAction.INSTANCE;
        }

        List<Integer> triggers = config.triggers();
        if (pePhase >= triggers.size()) {
            return NoOpAction.INSTANCE;
        }

        int threshold = triggers.get(pePhase);
        if (shortPeLtp.amount().compareTo(BigDecimal.valueOf(threshold)) >= 0) {
            return new RollPairAction(PairType.CE);
        }

        return NoOpAction.INSTANCE;
    }
}
