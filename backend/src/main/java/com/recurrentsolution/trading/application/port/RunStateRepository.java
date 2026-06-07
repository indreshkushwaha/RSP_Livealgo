package com.recurrentsolution.trading.application.port;

import com.recurrentsolution.trading.domain.run.RunState;

import java.util.List;
import java.util.UUID;

/**
 * RunStateRepository — port for persisting the append-only run state transition log.
 *
 * <h2>Append-only contract</h2>
 * This repository has no {@code findById}, {@code update}, or {@code delete} method.
 * Run states are always queried in bulk by run ID. Individual state rows are never
 * retrieved in isolation — the full history matters.
 *
 * <h2>Who calls this?</h2>
 * Only the {@code RunOrchestrator}, after calling {@link com.recurrentsolution.trading.domain.run.Run#drainPendingStateTransitions()}.
 * No use case or REST controller should call this directly.
 */
public interface RunStateRepository {

    /** Persist a new state transition record. */
    RunState save(RunState runState);

    /** Persist multiple state transitions in a single batch. */
    List<RunState> saveAll(List<RunState> runStates);

    /**
     * Find the full transition history for a Run, ordered by time ascending.
     * The RunDetailPage displays this as the timeline of the run's lifecycle.
     */
    List<RunState> findByRunIdOrderByTransitionedAt(UUID runId);
}
