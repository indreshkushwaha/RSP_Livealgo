package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.common.Quote;
import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.leg.OptionType;
import com.recurrentsolution.trading.domain.pair.OptionPair;
import com.recurrentsolution.trading.domain.pair.PairRole;
import com.recurrentsolution.trading.domain.pair.PairType;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.strategy.PhaseSpreadStrategyContext;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class PhaseSpreadContextFactory {

    public PhaseSpreadStrategyContext build(
            Run run,
            List<Leg> legs,
            List<OptionPair> pairs,
            Map<Instrument, Quote> quotes,
            Set<PairType> rollsInProgress) {

        OptionPair cePair = pairs.stream().filter(p -> p.pairType() == PairType.CE).findFirst().orElse(null);
        OptionPair pePair = pairs.stream().filter(p -> p.pairType() == PairType.PE).findFirst().orElse(null);

        Money shortCeLtp = shortLtp(legs, OptionType.CE, quotes);
        Money shortPeLtp = shortLtp(legs, OptionType.PE, quotes);

        final UUID runId = run.id();
        final RunStatus status = run.status();
        final String target = run.targetInstrument();
        final LocalDate expiry = run.expiryDate();
        final int qty = run.totalQuantity();
        final Money maxLoss = run.maxLossLimit();
        final Money unrealised = run.unrealisedPnl();
        final Money realised = run.realisedPnl();
        final List<Instrument> instruments = legs.stream().map(Leg::instrument).distinct().toList();
        final long openLegs = legs.stream().filter(Leg::isOpen).count();
        final long closedLegs = legs.stream().filter(Leg::isClosed).count();
        final PhaseSpreadConfig config = run.configSnapshot();

        return new PhaseSpreadStrategyContext() {
            @Override public UUID runId() { return runId; }
            @Override public RunStatus status() { return status; }
            @Override public String targetInstrument() { return target; }
            @Override public LocalDate expiryDate() { return expiry; }
            @Override public int totalQuantity() { return qty; }
            @Override public Money maxLossLimit() { return maxLoss; }
            @Override public Money unrealisedPnl() { return unrealised; }
            @Override public Money realisedPnl() { return realised; }
            @Override public List<Instrument> subscribedInstruments() { return instruments; }
            @Override public int openLegCount() { return (int) openLegs; }
            @Override public int closedLegCount() { return (int) closedLegs; }
            @Override public PhaseSpreadConfig config() { return config; }
            @Override public Money shortCeLtp() { return shortCeLtp; }
            @Override public Money shortPeLtp() { return shortPeLtp; }
            @Override public OptionPair cePair() { return cePair; }
            @Override public OptionPair pePair() { return pePair; }
            @Override public boolean isRollInProgress(PairType type) {
                return rollsInProgress.contains(type);
            }
        };
    }

    private Money shortLtp(List<Leg> legs, OptionType type, Map<Instrument, Quote> quotes) {
        return legs.stream()
                .filter(l -> l.pairRole() == PairRole.SHORT && l.optionType() == type)
                .filter(Leg::isOpen)
                .map(Leg::instrument)
                .map(quotes::get)
                .filter(q -> q != null)
                .map(Quote::lastTradedPrice)
                .findFirst()
                .orElse(Money.ZERO);
    }
}
