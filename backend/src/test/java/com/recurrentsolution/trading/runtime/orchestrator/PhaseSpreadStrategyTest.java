package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.pair.OptionPair;
import com.recurrentsolution.trading.domain.pair.PairStatus;
import com.recurrentsolution.trading.domain.pair.PairType;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.strategy.*;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PhaseSpreadStrategy")
class PhaseSpreadStrategyTest {

    private PhaseSpreadStrategy strategy;

    private static final PhaseSpreadConfig CONFIG = new PhaseSpreadConfig(
            50, 15, 300, 4, new BigDecimal("10000"),
            DayOfWeek.MONDAY, LocalTime.of(15, 0),
            DayOfWeek.WEDNESDAY, LocalTime.of(15, 15),
            List.of(76, 98, 115, 134), 150
    );

    @BeforeEach
    void setUp() {
        strategy = new PhaseSpreadStrategy();
    }

    @Test
    @DisplayName("returns RollPairAction for CE when short CE LTP crosses phase trigger")
    void ceRollAtTrigger() {
        StrategyAction action = strategy.evaluate(
                context(RunStatus.ACTIVE, Money.of("80"), Money.of("40"), 0, 0, false, false),
                Map.of());

        assertThat(action).isInstanceOf(RollPairAction.class);
        assertThat(((RollPairAction) action).pairType()).isEqualTo(PairType.CE);
    }

    @Test
    @DisplayName("returns RollPairAction for PE when CE does not trigger but PE does")
    void peRollAtTrigger() {
        StrategyAction action = strategy.evaluate(
                context(RunStatus.ACTIVE, Money.of("50"), Money.of("80"), 0, 0, false, false),
                Map.of());

        assertThat(action).isInstanceOf(RollPairAction.class);
        assertThat(((RollPairAction) action).pairType()).isEqualTo(PairType.PE);
    }

    @Test
    @DisplayName("returns ClosePairAction at final phase when LTP crosses finalTrigger")
    void finalClose() {
        StrategyAction action = strategy.evaluate(
                context(RunStatus.ACTIVE, Money.of("155"), Money.of("40"), 3, 0, false, false),
                Map.of());

        assertThat(action).isInstanceOf(ClosePairAction.class);
        assertThat(((ClosePairAction) action).pairType()).isEqualTo(PairType.CE);
    }

    @Test
    @DisplayName("returns SquareOffAction when stoploss breached")
    void stoploss() {
        StrategyAction action = strategy.evaluate(
                new PhaseSpreadStrategyContext() {
                    @Override public UUID runId() { return UUID.randomUUID(); }
                    @Override public RunStatus status() { return RunStatus.ACTIVE; }
                    @Override public String targetInstrument() { return "SENSEX"; }
                    @Override public LocalDate expiryDate() { return LocalDate.now(); }
                    @Override public int totalQuantity() { return 20; }
                    @Override public Money maxLossLimit() { return Money.of("10000"); }
                    @Override public Money unrealisedPnl() { return Money.of("-8000"); }
                    @Override public Money realisedPnl() { return Money.of("-3000"); }
                    @Override public List<com.recurrentsolution.trading.domain.common.Instrument> subscribedInstruments() { return List.of(); }
                    @Override public int openLegCount() { return 4; }
                    @Override public int closedLegCount() { return 0; }
                    @Override public PhaseSpreadConfig config() { return CONFIG; }
                    @Override public Money shortCeLtp() { return Money.of("50"); }
                    @Override public Money shortPeLtp() { return Money.of("50"); }
                    @Override public OptionPair cePair() { return activePair(PairType.CE, 0); }
                    @Override public OptionPair pePair() { return activePair(PairType.PE, 0); }
                    @Override public boolean isRollInProgress(PairType type) { return false; }
                },
                Map.of());

        assertThat(action).isInstanceOf(SquareOffAction.class);
    }

    @Test
    @DisplayName("returns NoOp when LTP below threshold")
    void noOpBelowThreshold() {
        StrategyAction action = strategy.evaluate(
                context(RunStatus.ACTIVE, Money.of("50"), Money.of("50"), 0, 0, false, false),
                Map.of());

        assertThat(action).isInstanceOf(NoOpAction.class);
    }

    @Test
    @DisplayName("returns NoOp when roll in progress")
    void noOpDuringRoll() {
        StrategyAction action = strategy.evaluate(
                context(RunStatus.ACTIVE, Money.of("80"), Money.of("40"), 0, 0, true, true),
                Map.of());

        assertThat(action).isInstanceOf(NoOpAction.class);
    }

    private PhaseSpreadStrategyContext context(
            RunStatus status,
            Money shortCe,
            Money shortPe,
            int cePhase,
            int pePhase,
            boolean ceRollInProgress,
            boolean peRollInProgress) {
        return new PhaseSpreadStrategyContext() {
            @Override public UUID runId() { return UUID.randomUUID(); }
            @Override public RunStatus status() { return status; }
            @Override public String targetInstrument() { return "SENSEX"; }
            @Override public LocalDate expiryDate() { return LocalDate.now(); }
            @Override public int totalQuantity() { return 20; }
            @Override public Money maxLossLimit() { return Money.of("10000"); }
            @Override public Money unrealisedPnl() { return Money.ZERO; }
            @Override public Money realisedPnl() { return Money.ZERO; }
            @Override public List<com.recurrentsolution.trading.domain.common.Instrument> subscribedInstruments() { return List.of(); }
            @Override public int openLegCount() { return 4; }
            @Override public int closedLegCount() { return 0; }
            @Override public PhaseSpreadConfig config() { return CONFIG; }
            @Override public Money shortCeLtp() { return shortCe; }
            @Override public Money shortPeLtp() { return shortPe; }
            @Override public OptionPair cePair() { return activePair(PairType.CE, cePhase); }
            @Override public OptionPair pePair() { return activePair(PairType.PE, pePhase); }
            @Override public boolean isRollInProgress(PairType type) {
                return type == PairType.CE ? ceRollInProgress : peRollInProgress;
            }
        };
    }

    private OptionPair activePair(PairType type, int phase) {
        UUID shortId = UUID.randomUUID();
        UUID longId = UUID.randomUUID();
        return OptionPair.reconstitute(
                UUID.randomUUID(), UUID.randomUUID(), type, PairStatus.ACTIVE, phase,
                shortId, longId, java.time.Instant.now(), java.time.Instant.now());
    }
}
