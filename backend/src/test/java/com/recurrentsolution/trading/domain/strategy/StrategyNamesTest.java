package com.recurrentsolution.trading.domain.strategy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("StrategyNames")
class StrategyNamesTest {

    @Test
    @DisplayName("resolves canonical and legacy PHASE_SPREAD aliases")
    void resolvesPhaseSpreadAliases() {
        assertThat(StrategyNames.resolve("PHASE_SPREAD")).isEqualTo(StrategyNames.PHASE_SPREAD);
        assertThat(StrategyNames.resolve("phase_spread")).isEqualTo(StrategyNames.PHASE_SPREAD);
        assertThat(StrategyNames.resolve("PhasedSpread")).isEqualTo(StrategyNames.PHASE_SPREAD);
        assertThat(StrategyNames.resolve("  PhasedSpread  ")).isEqualTo(StrategyNames.PHASE_SPREAD);
    }

    @Test
    @DisplayName("passes through other strategy names unchanged")
    void passesThroughOtherNames() {
        assertThat(StrategyNames.resolve("ShortStraddle")).isEqualTo(StrategyNames.SHORT_STRADDLE);
    }

    @Test
    @DisplayName("isPhaseSpread recognizes legacy alias")
    void isPhaseSpreadRecognizesLegacyAlias() {
        assertThat(StrategyNames.isPhaseSpread("PhasedSpread")).isTrue();
        assertThat(StrategyNames.isPhaseSpread("ShortStraddle")).isFalse();
    }
}
