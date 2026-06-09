package com.recurrentsolution.trading.domain.strategy;

import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.pair.OptionPair;
import com.recurrentsolution.trading.domain.pair.PairStatus;
import com.recurrentsolution.trading.domain.pair.PairType;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;

/**
 * Extended strategy context for PHASE_SPREAD tick evaluation.
 */
public interface PhaseSpreadStrategyContext extends StrategyContext {

    PhaseSpreadConfig config();

    Money shortCeLtp();

    Money shortPeLtp();

    OptionPair cePair();

    OptionPair pePair();

    default boolean isPairActive(PairType type) {
        OptionPair pair = type == PairType.CE ? cePair() : pePair();
        return pair != null && pair.status() == PairStatus.ACTIVE;
    }

    default boolean isPairFinalClosed(PairType type) {
        OptionPair pair = type == PairType.CE ? cePair() : pePair();
        return pair != null && pair.status() == PairStatus.FINAL_CLOSED;
    }

    /** True while orchestrator is executing a roll for this pair type. */
    boolean isRollInProgress(PairType type);
}
