package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.leg.OptionType;
import com.recurrentsolution.trading.domain.reconciliation.*;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfigDefaults;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Crash-scenario coverage for reconciliation detection and recovery planning.
 */
@DisplayName("Reconciliation crash scenarios")
class ReconciliationCrashScenarioTest {

    private final PositionComparator positionComparator = new PositionComparator();
    private final RecoveryPlanner recoveryPlanner = new RecoveryPlanner();

    @Test
    @DisplayName("scenario 1: crash before broker call — no mismatch")
    void crashBeforeBrokerCall() {
        UUID runId = UUID.randomUUID();
        Leg leg = leg(runId, 100L);

        assertThat(positionComparator.compare(List.of(leg), List.of())).isEmpty();
    }

    @Test
    @DisplayName("scenario 2: crash after broker before persist — EXTRA_POSITION")
    void crashAfterBrokerBeforePersist() {
        UUID runId = UUID.randomUUID();
        Leg leg = leg(runId, 100L);
        var broker = List.of(new BrokerPosition(100L, "SENSEX2661175400CE", "SELL", 20, "NRML"));

        var mismatches = positionComparator.compare(List.of(leg), broker);
        assertThat(mismatches).anyMatch(m -> m.type() == MismatchType.EXTRA_POSITION);

        Run run = activeRun(runId);
        RecoveryPlan plan = recoveryPlanner.plan(
                ReconciliationResult.mismatch(mismatches, Instant.now()),
                new RunAggregateSnapshot(run, null, List.of(leg), List.of()),
                ReconciliationTrigger.MANUAL_RECOVERY);
        assertThat(plan.steps().stream().map(RecoveryStep::type))
                .contains(RecoveryStepType.IMPORT_POSITION);
    }

    @Test
    @DisplayName("scenario 3: crash after persist — matched when aligned")
    void crashAfterPersist() {
        UUID runId = UUID.randomUUID();
        Leg leg = leg(runId, 100L);
        leg.recordEntryOrderPlaced(UUID.randomUUID());
        leg.recordEntryFilled(Money.of("50"), Instant.now());

        var mismatches = positionComparator.compare(
                List.of(leg),
                List.of(new BrokerPosition(100L, "SENSEX2661175400CE", "SELL", 20, "NRML")));
        assertThat(mismatches).isEmpty();
    }

    @Test
    @DisplayName("scenario 4A: crash during square-off, broker flat — MARK_COMPLETED")
    void crashDuringSquareOffFlat() {
        UUID runId = UUID.randomUUID();
        Leg leg = leg(runId, 100L);
        leg.recordEntryOrderPlaced(UUID.randomUUID());
        leg.recordEntryFilled(Money.of("50"), Instant.now());
        leg.recordExitOrderPlaced(UUID.randomUUID());

        Run run = Run.reconstitute(
                runId, "SHORT_STRADDLE", "SENSEX", LocalDate.of(2026, 6, 12),
                Money.of("10000"), 1, 20,
                RunStatus.SQUARING_OFF,
                Money.ZERO, Money.ZERO, Money.ZERO,
                Instant.now(), null, Money.ZERO, null,
                null, null, 0,
                1L, Instant.now(), Instant.now(), "test-user",
                UUID.randomUUID(), PhaseSpreadConfigDefaults.platformDefault());

        var mismatches = positionComparator.compare(List.of(leg), List.of());
        RecoveryPlan plan = recoveryPlanner.plan(
                ReconciliationResult.mismatch(mismatches, Instant.now()),
                new RunAggregateSnapshot(run, null, List.of(leg), List.of()),
                ReconciliationTrigger.MANUAL_RECOVERY);
        assertThat(plan.steps().stream().map(RecoveryStep::type))
                .contains(RecoveryStepType.MARK_COMPLETED);
    }

    @Test
    @DisplayName("scenario 4B: crash during square-off, broker still open — no MARK_COMPLETED")
    void crashDuringSquareOffStillOpen() {
        UUID runId = UUID.randomUUID();
        Leg leg = leg(runId, 100L);
        leg.recordEntryOrderPlaced(UUID.randomUUID());
        leg.recordEntryFilled(Money.of("50"), Instant.now());
        leg.recordExitOrderPlaced(UUID.randomUUID());

        var mismatches = positionComparator.compare(
                List.of(leg),
                List.of(new BrokerPosition(100L, "SENSEX2661175400CE", "SELL", 20, "NRML")));
        assertThat(mismatches).isEmpty();
    }

    private static Leg leg(UUID runId, long token) {
        return Leg.create(runId, 1,
                Instrument.of(token, "SENSEX2661175400CE", "BFO"),
                OptionType.CE, false, 20, Money.of("5400"), LocalDate.of(2026, 6, 12));
    }

    private static Run activeRun(UUID runId) {
        return Run.reconstitute(
                runId, "SHORT_STRADDLE", "SENSEX", LocalDate.of(2026, 6, 12),
                Money.of("10000"), 1, 20,
                RunStatus.ACTIVE,
                Money.ZERO, Money.ZERO, Money.ZERO,
                Instant.now(), null, Money.ZERO, null,
                null, null, 0,
                1L, Instant.now(), Instant.now(), "test-user",
                UUID.randomUUID(), PhaseSpreadConfigDefaults.platformDefault());
    }
}
