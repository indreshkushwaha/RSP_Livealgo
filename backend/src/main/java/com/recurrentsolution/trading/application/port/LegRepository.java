package com.recurrentsolution.trading.application.port;

import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.leg.LegStatus;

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
    Leg save(Leg leg);

    /** Persist multiple legs in a single batch. More efficient than looping {@code save}. */
    List<Leg> saveAll(List<Leg> legs);

    /** Find a Leg by its primary key. */
    Optional<Leg> findById(UUID id);

    /**
     * Find all Legs belonging to a Run, ordered by their leg_number ascending.
     * Leg ordering matters: it determines hedge priority in recovery scenarios.
     */
    List<Leg> findByRunIdOrderByLegNumber(UUID runId);

    /**
     * Find all Legs in a specific status, across all runs.
     * Used by the reconciliation service to detect stuck legs.
     */
    List<Leg> findByStatus(LegStatus status);
}
