package com.recurrentsolution.trading.application.port;

import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * RunRepository — port for persisting and querying Run aggregates.
 *
 * <h2>Port / Adapter pattern</h2>
 * This interface is defined in the {@code application} layer. The concrete
 * implementation ({@code JpaRunRepository}) lives in the {@code infrastructure}
 * layer. The application layer never imports the adapter.
 *
 * <h2>Method naming convention</h2>
 * Methods follow domain language, not JPA vocabulary:
 * {@code save} not {@code saveAndFlush}, {@code findById} not {@code getOne}.
 *
 * <h2>No Spring annotations here</h2>
 * The port is a plain Java interface. Spring annotations (@Repository, @Transactional)
 * belong on the adapter implementation, not on the port.
 */
public interface RunRepository {

    /**
     * Persist a Run aggregate. Handles both insert (new) and update (existing).
     *
     * @param run  the Run to persist — must not be null
     * @return the saved Run (may differ from input if the adapter sets generated fields)
     */
    Run save(Run run);

    /**
     * Retrieve a Run by its primary key.
     *
     * @param id  the Run UUID
     * @return {@code Optional.of(run)} if found, {@code Optional.empty()} if not
     */
    Optional<Run> findById(UUID id);

    /**
     * Retrieve all Runs ordered by creation time descending.
     * The RunsPage UI calls this to populate the run list.
     */
    List<Run> findAllOrderedByCreatedAtDesc();

    /**
     * Retrieve all Runs in the given statuses.
     * The RunOrchestrator calls this at startup to reload live runs.
     */
    List<Run> findByStatusIn(List<RunStatus> statuses);

    /**
     * Returns true if any run with the given status exists.
     * Used by the broker session guard to prevent activating runs without a broker session.
     */
    boolean existsByStatus(RunStatus status);
}
