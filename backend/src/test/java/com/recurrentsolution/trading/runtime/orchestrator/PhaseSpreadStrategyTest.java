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

    private static final PhaseSpreadConfig CONFIG_WITH_TARGET = new PhaseSpreadConfig(
            50, 15, 300, 4, new BigDecimal("10000"), new BigDecimal("5000"),
            DayOfWeek.MONDAY, LocalTime.of(15, 0),
            DayOfWeek.WEDNESDAY, LocalTime.of(15, 15),
            List.of(76, 98, 115, 134), 150
    );

    @BeforeEach
    void setUp() {
        strategy = new PhaseSpreadStrategy();
    }

    @Test
    @DisplayName("CE premium crossing trigger rolls PE pair (cross-side)")
    void ceRollAtTrigger() {
        StrategyAction action = strategy.evaluate(
                context(RunStatus.ACTIVE, Money.of("80"), Money.of("40"), 0, 0, false, false),
                Map.of());

        assertThat(action).isInstanceOf(RollPairAction.class);
        assertThat(((RollPairAction) action).pairType()).isEqualTo(PairType.PE);
    }

    @Test
    @DisplayName("PE premium crossing trigger rolls CE pair when CE path does not fire")
    void peRollAtTrigger() {
        StrategyAction action = strategy.evaluate(
                context(RunStatus.ACTIVE, Money.of("50"), Money.of("80"), 0, 0, false, false),
                Map.of());

        assertThat(action).isInstanceOf(RollPairAction.class);
        assertThat(((RollPairAction) action).pairType()).isEqualTo(PairType.CE);
    }

    @Test
    @DisplayName("CE roll threshold uses ce_pair.phase not pe_pair.phase")
    void ceRollUsesCePhase() {
        StrategyAction action = strategy.evaluate(
                context(RunStatus.ACTIVE, Money.of("80"), Money.of("40"), 0, 2, false, false),
                Map.of());

        assertThat(action).isInstanceOf(RollPairAction.class);
        assertThat(((RollPairAction) action).pairType()).isEqualTo(PairType.PE);
    }

    @Test
    @DisplayName("returns ClosePairAction for CE at final ce_phase when CE LTP crosses finalTrigger")
    void finalClose() {
        StrategyAction action = strategy.evaluate(
                context(RunStatus.ACTIVE, Money.of("155"), Money.of("40"), 4, 0, false, false),
                Map.of());

        assertThat(action).isInstanceOf(ClosePairAction.class);
        assertThat(((ClosePairAction) action).pairType()).isEqualTo(PairType.CE);
    }

    @Test
    @DisplayName("returns ClosePairAction for PE at final pe_phase when PE LTP crosses finalTrigger")
    void peFinalClose() {
        StrategyAction action = strategy.evaluate(
                context(RunStatus.ACTIVE, Money.of("40"), Money.of("155"), 0, 4, false, false),
                Map.of());

        assertThat(action).isInstanceOf(ClosePairAction.class);
        assertThat(((ClosePairAction) action).pairType()).isEqualTo(PairType.PE);
    }

    @Test
    @DisplayName("CE final close takes priority over PE roll at same tick")
    void ceFinalCloseTakesPriorityOverPeRoll() {
        StrategyAction action = strategy.evaluate(
                context(RunStatus.ACTIVE, Money.of("155"), Money.of("40"), 4, 0, false, false),
                Map.of());

        assertThat(action).isInstanceOf(ClosePairAction.class);
        assertThat(((ClosePairAction) action).pairType()).isEqualTo(PairType.CE);
    }

    @Test
    @DisplayName("PE premium at phase 3 rolls CE using triggers[3]")
    void peRollAtPhase3UsesTrigger4() {
        StrategyAction roll = strategy.evaluate(
                context(RunStatus.ACTIVE, Money.of("50"), Money.of("140"), 0, 3, false, false),
                Map.of());
        assertThat(roll).isInstanceOf(RollPairAction.class);
        assertThat(((RollPairAction) roll).pairType()).isEqualTo(PairType.CE);

        StrategyAction noOp = strategy.evaluate(
                context(RunStatus.ACTIVE, Money.of("50"), Money.of("120"), 0, 3, false, false),
                Map.of());
        assertThat(noOp).isInstanceOf(NoOpAction.class);
    }

    @Test
    @DisplayName("CE premium at phase 3 rolls PE using triggers[3]")
    void ceRollAtPhase3UsesTrigger4() {
        StrategyAction roll = strategy.evaluate(
                context(RunStatus.ACTIVE, Money.of("140"), Money.of("50"), 3, 0, false, false),
                Map.of());
        assertThat(roll).isInstanceOf(RollPairAction.class);
        assertThat(((RollPairAction) roll).pairType()).isEqualTo(PairType.PE);

        StrategyAction noOp = strategy.evaluate(
                context(RunStatus.ACTIVE, Money.of("120"), Money.of("50"), 3, 0, false, false),
                Map.of());
        assertThat(noOp).isInstanceOf(NoOpAction.class);
    }

    @Test
    @DisplayName("at phase 3 premium above finalTrigger still rolls instead of final-close")
    void noFinalCloseAtPhase3() {
        StrategyAction action = strategy.evaluate(
                context(RunStatus.ACTIVE, Money.of("50"), Money.of("155"), 0, 3, false, false),
                Map.of());

        assertThat(action).isInstanceOf(RollPairAction.class);
        assertThat(((RollPairAction) action).pairType()).isEqualTo(PairType.CE);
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
    @DisplayName("returns SquareOffAction when target profit reached")
    void targetProfitReached() {
        StrategyAction action = strategy.evaluate(
                targetProfitContext(Money.of("3000"), Money.of("3000")),  // total 6000 >= 5000
                Map.of());

        assertThat(action).isInstanceOf(SquareOffAction.class);
    }

    @Test
    @DisplayName("does not square off when profit is below the target")
    void targetProfitNotReached() {
        StrategyAction action = strategy.evaluate(
                targetProfitContext(Money.of("2000"), Money.of("1000")),  // total 3000 < 5000
                Map.of());

        assertThat(action).isNotInstanceOf(SquareOffAction.class);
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
    @DisplayName("returns NoOp when PE roll in progress blocks CE-driven PE roll")
    void noOpDuringRoll() {
        StrategyAction action = strategy.evaluate(
                context(RunStatus.ACTIVE, Money.of("80"), Money.of("40"), 0, 0, false, true),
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

    /** Context with a target-profit config, short LTPs held at 50 (below roll thresholds). */
    private PhaseSpreadStrategyContext targetProfitContext(Money unrealised, Money realised) {
        return new PhaseSpreadStrategyContext() {
            @Override public UUID runId() { return UUID.randomUUID(); }
            @Override public RunStatus status() { return RunStatus.ACTIVE; }
            @Override public String targetInstrument() { return "SENSEX"; }
            @Override public LocalDate expiryDate() { return LocalDate.now(); }
            @Override public int totalQuantity() { return 20; }
            @Override public Money maxLossLimit() { return Money.of("10000"); }
            @Override public Money unrealisedPnl() { return unrealised; }
            @Override public Money realisedPnl() { return realised; }
            @Override public List<com.recurrentsolution.trading.domain.common.Instrument> subscribedInstruments() { return List.of(); }
            @Override public int openLegCount() { return 4; }
            @Override public int closedLegCount() { return 0; }
            @Override public PhaseSpreadConfig config() { return CONFIG_WITH_TARGET; }
            @Override public Money shortCeLtp() { return Money.of("50"); }
            @Override public Money shortPeLtp() { return Money.of("50"); }
            @Override public OptionPair cePair() { return activePair(PairType.CE, 0); }
            @Override public OptionPair pePair() { return activePair(PairType.PE, 0); }
            @Override public boolean isRollInProgress(PairType type) { return false; }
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
