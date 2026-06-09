package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Quote;
import com.recurrentsolution.trading.domain.strategy.NoOpAction;
import com.recurrentsolution.trading.domain.strategy.Strategy;
import com.recurrentsolution.trading.domain.strategy.StrategyAction;
import com.recurrentsolution.trading.domain.strategy.StrategyContext;
import org.springframework.stereotype.Component;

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
        // Scheduled strategy: entry and exit are triggered by ScheduledTaskFiredEvent,
        // so tick evaluation does nothing by default.
        return NoOpAction.INSTANCE;
    }
}
