package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.reconciliation.ReconciliationResult;
import com.recurrentsolution.trading.domain.reconciliation.ReconciliationTrigger;
import com.recurrentsolution.trading.domain.reconciliation.RecoveryPlan;
import com.recurrentsolution.trading.domain.reconciliation.RecoveryStep;
import com.recurrentsolution.trading.domain.reconciliation.RecoveryStepType;
import com.recurrentsolution.trading.domain.reconciliation.RunAggregateSnapshot;
import com.recurrentsolution.trading.domain.reconciliation.Mismatch;
import com.recurrentsolution.trading.domain.reconciliation.MismatchType;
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

@DisplayName("RecoveryPlanner")
class RecoveryPlannerTest {

    private final RecoveryPlanner planner = new RecoveryPlanner();

    @Test
    @DisplayName("crash after broker before persist plans IMPORT_POSITION")
    void extraPositionPlansImport() {
        UUID runId = UUID.randomUUID();
        Run run = Run.reconstitute(
                runId, "SHORT_STRADDLE", "SENSEX", LocalDate.of(2026, 6, 12),
                Money.of("10000"), 1, 20,
                RunStatus.ACTIVE,
                Money.ZERO, Money.ZERO, Money.ZERO,
                Instant.now(), null, Money.ZERO, null,
                null, null, 0,
                1L, Instant.now(), Instant.now(), "test-user",
                UUID.randomUUID(), PhaseSpreadConfigDefaults.platformDefault());

        RunAggregateSnapshot aggregate = new RunAggregateSnapshot(run, null, List.of(), List.of());
        ReconciliationResult result = ReconciliationResult.mismatch(
                List.of(Mismatch.of(MismatchType.EXTRA_POSITION, "broker has CE position")),
                Instant.now());

        RecoveryPlan plan = planner.plan(result, aggregate, ReconciliationTrigger.MANUAL_RECOVERY);

        assertThat(plan.steps().stream().map(RecoveryStep::type))
                .contains(RecoveryStepType.IMPORT_POSITION, RecoveryStepType.REBUILD_MEMORY);
    }

    @Test
    @DisplayName("periodic mismatch does not plan IMPORT steps automatically")
    void periodicSkipsImportSteps() {
        UUID runId = UUID.randomUUID();
        Run run = Run.reconstitute(
                runId, "SHORT_STRADDLE", "SENSEX", LocalDate.of(2026, 6, 12),
                Money.of("10000"), 1, 20,
                RunStatus.ACTIVE,
                Money.ZERO, Money.ZERO, Money.ZERO,
                Instant.now(), null, Money.ZERO, null,
                null, null, 0,
                1L, Instant.now(), Instant.now(), "test-user",
                UUID.randomUUID(), PhaseSpreadConfigDefaults.platformDefault());

        ReconciliationResult result = ReconciliationResult.mismatch(
                List.of(Mismatch.of(MismatchType.EXTRA_POSITION, "broker has CE position")),
                Instant.now());

        RecoveryPlan plan = planner.plan(result,
                new RunAggregateSnapshot(run, null, List.of(), List.of()),
                ReconciliationTrigger.PERIODIC);

        assertThat(plan.steps().stream().map(RecoveryStep::type))
                .doesNotContain(RecoveryStepType.IMPORT_POSITION, RecoveryStepType.IMPORT_ORDER)
                .contains(RecoveryStepType.REBUILD_MEMORY);
    }

    @Test
    @DisplayName("square-off with flat broker plans MARK_COMPLETED")
    void positionMissingDuringSquareOff() {
        UUID runId = UUID.randomUUID();
        Run run = Run.reconstitute(
                runId, "SHORT_STRADDLE", "SENSEX", LocalDate.of(2026, 6, 12),
                Money.of("10000"), 1, 20,
                RunStatus.SQUARING_OFF,
                Money.ZERO, Money.ZERO, Money.ZERO,
                Instant.now(), null, Money.ZERO, null,
                null, null, 0,
                1L, Instant.now(), Instant.now(), "test-user",
                UUID.randomUUID(), PhaseSpreadConfigDefaults.platformDefault());

        RunAggregateSnapshot aggregate = new RunAggregateSnapshot(run, null, List.of(), List.of());
        ReconciliationResult result = ReconciliationResult.mismatch(
                List.of(Mismatch.forLeg(
                        MismatchType.POSITION_MISSING, "leg open broker flat", UUID.randomUUID())),
                Instant.now());

        RecoveryPlan plan = planner.plan(result, aggregate, ReconciliationTrigger.STARTUP);

        assertThat(plan.steps().stream().map(RecoveryStep::type))
                .contains(RecoveryStepType.MARK_COMPLETED);
    }
}
