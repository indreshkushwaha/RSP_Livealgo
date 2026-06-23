package com.recurrentsolution.trading.application.dto;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.leg.OptionType;
import com.recurrentsolution.trading.domain.pair.OptionPair;
import com.recurrentsolution.trading.domain.pair.PairRole;
import com.recurrentsolution.trading.domain.pair.PairStatus;
import com.recurrentsolution.trading.domain.pair.PairType;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfigDefaults;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Run Detail response mapping (config snapshot + pairs + leg pair fields)")
class RunDetailResponseMappingTest {

    @Test
    @DisplayName("RunResponse embeds the frozen config snapshot for a phase-spread run")
    void runResponseIncludesConfigSnapshot() {
        Run run = Run.reconstitute(
                UUID.randomUUID(), "PHASE_SPREAD", "SENSEX", LocalDate.of(2026, 6, 12),
                Money.of("10000"), 1, 20,
                RunStatus.ACTIVE,
                Money.ZERO, Money.ZERO, Money.ZERO,
                Instant.now(), null, Money.ZERO, null,
                null, null, 0,
                1L, Instant.now(), Instant.now(), "test-user",
                UUID.randomUUID(), PhaseSpreadConfigDefaults.platformDefault());

        RunResponse response = RunResponse.from(run);

        assertThat(response.configSnapshot()).isNotNull();
        assertThat(response.configSnapshot().targetPremium()).isEqualTo(50);
        assertThat(response.configSnapshot().triggers()).containsExactly(76, 98, 115, 134);
    }

    @Test
    @DisplayName("OptionPairResponse maps pair type, status, phase and leg refs")
    void optionPairResponseMapsFields() {
        UUID shortId = UUID.randomUUID();
        UUID longId = UUID.randomUUID();
        OptionPair pair = OptionPair.reconstitute(
                UUID.randomUUID(), UUID.randomUUID(), PairType.CE, PairStatus.ACTIVE, 2,
                shortId, longId, Instant.now(), Instant.now());

        OptionPairResponse response = OptionPairResponse.from(pair);

        assertThat(response.pairType()).isEqualTo(PairType.CE);
        assertThat(response.status()).isEqualTo(PairStatus.ACTIVE);
        assertThat(response.phase()).isEqualTo(2);
        assertThat(response.shortLegId()).isEqualTo(shortId);
        assertThat(response.longLegId()).isEqualTo(longId);
    }

    @Test
    @DisplayName("LegResponse carries pairId and pairRole")
    void legResponseIncludesPairFields() {
        UUID runId = UUID.randomUUID();
        UUID pairId = UUID.randomUUID();
        Instrument ce = Instrument.of(100L, "SENSEX2661175400CE", "BFO");
        Leg leg = Leg.create(runId, 1, ce, OptionType.CE, false, 20,
                Money.of("5400"), LocalDate.of(2026, 6, 12), pairId, PairRole.SHORT);

        LegResponse response = LegResponse.from(leg);

        assertThat(response.pairId()).isEqualTo(pairId);
        assertThat(response.pairRole()).isEqualTo(PairRole.SHORT);
    }
}
