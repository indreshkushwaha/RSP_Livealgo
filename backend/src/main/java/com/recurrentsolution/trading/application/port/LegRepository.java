package com.recurrentsolution.trading.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * LegRepository — port for persisting and querying Leg entities.
 *
 * <p>A Leg belongs to a Run. All queries are scoped to a {@code runId}
 * to make query costs predictable and prevent accidental cross-run joins.</p>
 */
public interface LegRepository {

    /** Persist or update a Leg. */
    <T> T save(T leg);

    /** Persist multiple legs in a single batch. More efficient than looping {@code save}. */
    <T> List<T> saveAll(List<T> legs);

    /** Find a Leg by its primary key. */
    <T> Optional<T> findById(UUID id);

    /**
     * Find all Legs belonging to a Run, ordered by their creation time.
     * The ordering is important: leg sequence determines hedge priority in recovery.
     */
    <T> List<T> findByRunIdOrderByCreatedAt(UUID runId);

    /**
     * Find all Legs in a specific status, across all runs.
     * Used by the reconciliation service to find legs that may be stuck.
     */
    <T> List<T> findByStatus(String status);
}
