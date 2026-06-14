package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfigDefaults;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.shared.exception.InvalidRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("EntryFailureMessages")
class EntryFailureMessagesTest {

    @Test
    @DisplayName("maps short CE premium tolerance error to user-facing copy")
    void mapsShortCePremiumError() {
        String message = EntryFailureMessages.from(
                new InvalidRequestException("shortCe", "no CE strike within premium tolerance of 50"));

        assertThat(message).contains("CE");
        assertThat(message).contains("₹50");
        assertThat(message).contains("Target Premium");
    }

    @Test
    @DisplayName("maps hedge strike error")
    void mapsHedgeStrikeError() {
        String message = EntryFailureMessages.fromMessage("no CE hedge at strike 79300");

        assertThat(message).contains("hedge");
        assertThat(message).contains("79300");
        assertThat(message).contains("Hedge Distance");
    }

    @Test
    @DisplayName("maps empty option chain error")
    void mapsEmptyChainError() {
        String message = EntryFailureMessages.fromMessage("no SENSEX options available for expiry");

        assertThat(message).contains("SENSEX");
        assertThat(message).contains("expiry");
    }

    @Test
    @DisplayName("SCHEDULED run can be force-completed after entry failure")
    void scheduledForceCompleteAfterEntryFailure() {
        Run run = Run.createScheduled(
                "PHASE_SPREAD", "SENSEX", LocalDate.of(2026, 6, 12),
                Money.of("10000"), 1, 20,
                UUID.randomUUID(), PhaseSpreadConfigDefaults.platformDefault(),
                "test-user"
        );

        run.recordEntryFailure("test failure");
        run.forceComplete(java.time.Instant.now(), "SYSTEM", "test failure");

        assertThat(run.status()).isEqualTo(RunStatus.COMPLETED);
        assertThat(run.failureReason()).isEqualTo("test failure");
        assertThat(run.recoveryAttempts()).isZero();
    }
}
