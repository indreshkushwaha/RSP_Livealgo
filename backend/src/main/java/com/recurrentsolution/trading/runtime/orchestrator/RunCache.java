package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.run.Run;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * RunCache — in-memory registry of all active Run aggregates and their Legs.
 *
 * <h2>Why in-memory?</h2>
 * <p>Strategy evaluation happens on every market tick — potentially 100–1000 times
 * per second across all active runs. A database read on every tick would saturate
 * the connection pool within seconds. {@code RunCache} eliminates this by holding
 * the live state in a {@link ConcurrentHashMap}.</p>
 *
 * <h2>Consistency contract</h2>
 * <p>The {@link RunOrchestrator} is the sole writer of {@code RunCache}. After every
 * mutation cycle (a tick evaluation that results in a state change), the orchestrator
 * must call {@link #put(Run, List)} to keep the cache consistent with the database.</p>
 *
 * <h2>Startup</h2>
 * <p>On application start, {@link RunOrchestrator} loads all live runs from the
 * database and populates this cache. Only runs in "operational" statuses
 * ({@code AWAITING_ENTRY}, {@code ACTIVE}, {@code SQUARING_OFF},
 * {@code RECOVERY_PENDING}, {@code DEGRADED}) are loaded. Completed and
 * manually-intervened runs are left out — they require no tick processing.</p>
 *
 * <h2>Thread safety</h2>
 * <p>Reads and writes are atomic because the value ({@link RunSnapshot}) is
 * replaced as a whole on every update. Individual fields within a snapshot are
 * never mutated in place — the orchestrator always calls {@code put()} with a
 * fully-updated snapshot after committing to the database.</p>
 *
 * <h2>Architecture note</h2>
 * Runtime layer — Spring-managed singleton so it can be injected into both
 * {@link RunOrchestrator} (sole writer) and {@code HealthService} (read-only consumer).
 */
@Component
public class RunCache {

    private static final Logger log = LoggerFactory.getLogger(RunCache.class);

    /**
     * Immutable snapshot of a Run and its Legs at a point in time.
     * Replaced atomically on every mutation.
     *
     * @param run   the Run aggregate root (mutable domain object, but replaced atomically)
     * @param legs  unmodifiable list of Legs ordered by leg_number
     */
    public record RunSnapshot(Run run, List<Leg> legs) {
        public RunSnapshot {
            Objects.requireNonNull(run,  "run must not be null");
            Objects.requireNonNull(legs, "legs must not be null");
            legs = List.copyOf(legs);
        }

        /** Convenience: count of legs in ACTIVE status. */
        public long openLegCount() {
            return legs.stream().filter(Leg::isOpen).count();
        }

        /** Convenience: count of legs in CLOSED status. */
        public long closedLegCount() {
            return legs.stream().filter(Leg::isClosed).count();
        }
    }

    private final ConcurrentHashMap<UUID, RunSnapshot> cache = new ConcurrentHashMap<>();

    // ── Write operations ──────────────────────────────────────────────────

    /**
     * Insert or replace the cached snapshot for a run.
     * Called by the orchestrator after loading from DB or after every mutation.
     *
     * @param run   the run (may have been mutated this cycle)
     * @param legs  the current list of legs for this run
     */
    public void put(Run run, List<Leg> legs) {
        cache.put(run.id(), new RunSnapshot(run, legs));
        log.trace("RunCache.put runId={} status={} legs={}", run.id(), run.status(), legs.size());
    }

    /**
     * Remove a run from the cache. Called when a run reaches a terminal state.
     *
     * @param runId the run to evict
     */
    public void evict(UUID runId) {
        RunSnapshot removed = cache.remove(runId);
        if (removed != null) {
            log.debug("RunCache.evict runId={} (was {})", runId, removed.run().status());
        }
    }

    // ── Read operations ───────────────────────────────────────────────────

    /**
     * Returns the cached snapshot for the given run, or {@link Optional#empty()} if
     * the run is not in the cache (i.e. not currently active).
     */
    public Optional<RunSnapshot> get(UUID runId) {
        return Optional.ofNullable(cache.get(runId));
    }

    /**
     * Returns an unmodifiable view of all currently cached snapshots.
     * The returned collection is a point-in-time snapshot — modifications to the cache
     * after this call are not reflected.
     */
    public Collection<RunSnapshot> all() {
        return List.copyOf(cache.values());
    }

    /** Total number of runs currently in the cache. */
    public int size() {
        return cache.size();
    }

    /** Returns true if the cache contains an entry for the given run ID. */
    public boolean contains(UUID runId) {
        return cache.containsKey(runId);
    }
}
