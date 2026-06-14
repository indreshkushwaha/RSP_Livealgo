package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.domain.reconciliation.Mismatch;
import com.recurrentsolution.trading.domain.reconciliation.MismatchType;
import com.recurrentsolution.trading.domain.reconciliation.RecoveryPlan;
import com.recurrentsolution.trading.domain.reconciliation.RecoveryStep;
import com.recurrentsolution.trading.domain.reconciliation.RecoveryStepType;
import com.recurrentsolution.trading.domain.reconciliation.ReconciliationResult;
import com.recurrentsolution.trading.domain.reconciliation.ReconciliationTrigger;
import com.recurrentsolution.trading.domain.reconciliation.RunAggregateSnapshot;
import com.recurrentsolution.trading.domain.run.RunStatus;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Pure planner — maps mismatches to ordered recovery steps. Does not mutate state.
 */
@Component
public class RecoveryPlanner {

    private static final int MAX_AUTO_RECOVERY_ATTEMPTS = 3;

    public RecoveryPlan plan(
            ReconciliationResult result,
            RunAggregateSnapshot aggregate,
            ReconciliationTrigger trigger) {
        String triggerSource = trigger.name();
        UUID runId = aggregate.run().id();
        if (result.isMatched()) {
            return new RecoveryPlan(runId, List.of(), triggerSource);
        }

        Set<RecoveryStep> stepSet = new LinkedHashSet<>();
        List<Mismatch> mismatches = result.mismatches();
        boolean executeImportSteps = trigger == ReconciliationTrigger.MANUAL_RECOVERY
                || trigger == ReconciliationTrigger.POST_EXECUTION;

        for (Mismatch mismatch : mismatches) {
            planForMismatch(mismatch, aggregate, stepSet, executeImportSteps);
        }

        if (aggregate.run().recoveryAttempts() >= MAX_AUTO_RECOVERY_ATTEMPTS) {
            stepSet.add(RecoveryStep.of(
                    RecoveryStepType.MANUAL_INTERVENTION,
                    "Recovery attempts exceeded threshold"));
        }

        stepSet.add(RecoveryStep.of(RecoveryStepType.REBUILD_MEMORY, "Refresh in-memory run cache"));

        return new RecoveryPlan(runId, List.copyOf(stepSet), triggerSource);
    }

    private void planForMismatch(
            Mismatch mismatch,
            RunAggregateSnapshot aggregate,
            Set<RecoveryStep> steps,
            boolean executeImportSteps) {
        switch (mismatch.type()) {
            case EXTRA_POSITION -> {
                if (executeImportSteps) {
                    steps.add(RecoveryStep.of(
                            RecoveryStepType.IMPORT_POSITION,
                            mismatch.description(),
                            params(mismatch)));
                    steps.add(RecoveryStep.of(
                            RecoveryStepType.IMPORT_ORDER,
                            "Import broker order for extra position",
                            params(mismatch)));
                }
            }
            case POSITION_MISSING -> {
                if (aggregate.run().status() == RunStatus.SQUARING_OFF) {
                    steps.add(RecoveryStep.of(
                            RecoveryStepType.MARK_COMPLETED,
                            "Broker flat during square-off — mark run completed",
                            params(mismatch)));
                } else {
                    steps.add(RecoveryStep.of(
                            RecoveryStepType.SYNC_STATUS,
                            "Sync exit/entry order status — position missing at broker",
                            params(mismatch)));
                }
            }
            case QUANTITY_MISMATCH -> steps.add(RecoveryStep.of(
                    RecoveryStepType.SYNC_QUANTITY,
                    mismatch.description(),
                    params(mismatch)));
            case DIRECTION_MISMATCH -> steps.add(RecoveryStep.of(
                    RecoveryStepType.MANUAL_INTERVENTION,
                    mismatch.description(),
                    params(mismatch)));
            case ORDER_STATUS_MISMATCH -> steps.add(RecoveryStep.of(
                    RecoveryStepType.SYNC_STATUS,
                    mismatch.description(),
                    params(mismatch)));
            case EXTRA_ORDER -> {
                if (executeImportSteps) {
                    steps.add(RecoveryStep.of(
                            RecoveryStepType.IMPORT_ORDER,
                            mismatch.description(),
                            params(mismatch)));
                }
            }
        }
    }

    private static Map<String, String> params(Mismatch mismatch) {
        var builder = new java.util.HashMap<String, String>();
        if (mismatch.legId() != null) {
            builder.put("legId", mismatch.legId().toString());
        }
        if (mismatch.brokerOrderId() != null) {
            builder.put("brokerOrderId", mismatch.brokerOrderId());
        }
        return Map.copyOf(builder);
    }
}
