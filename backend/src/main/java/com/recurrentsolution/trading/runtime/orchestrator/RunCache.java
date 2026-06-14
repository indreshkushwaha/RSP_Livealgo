package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.pair.OptionPair;
import com.recurrentsolution.trading.domain.pair.PairType;
import com.recurrentsolution.trading.domain.run.Run;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * RunCache — in-memory registry of all active Run aggregates, Legs, and OptionPairs.
 */
@Component
public class RunCache {

    private static final Logger log = LoggerFactory.getLogger(RunCache.class);

    public record RunSnapshot(Run run, List<Leg> legs, List<OptionPair> pairs) {
        public RunSnapshot(Run run, List<Leg> legs) {
            this(run, legs, List.of());
        }

        public RunSnapshot {
            Objects.requireNonNull(run,  "run must not be null");
            Objects.requireNonNull(legs, "legs must not be null");
            Objects.requireNonNull(pairs, "pairs must not be null");
            legs = List.copyOf(legs);
            pairs = List.copyOf(pairs);
        }

        public long openLegCount() {
            return legs.stream().filter(Leg::isOpen).count();
        }

        public long closedLegCount() {
            return legs.stream().filter(Leg::isClosed).count();
        }

        public Optional<OptionPair> pairOfType(PairType type) {
            return pairs.stream().filter(p -> p.pairType() == type).findFirst();
        }
    }

    private final ConcurrentHashMap<UUID, RunSnapshot> cache = new ConcurrentHashMap<>();

    public void put(Run run, List<Leg> legs) {
        RunSnapshot existing = cache.get(run.id());
        put(run, legs, existing != null ? existing.pairs() : List.of());
    }

    public void put(Run run, List<Leg> legs, List<OptionPair> pairs) {
        cache.put(run.id(), new RunSnapshot(run, legs, pairs));
        log.trace("RunCache.put runId={} status={} legs={} pairs={}",
                run.id(), run.status(), legs.size(), pairs.size());
    }

    public void evict(UUID runId) {
        RunSnapshot removed = cache.remove(runId);
        if (removed != null) {
            log.debug("RunCache.evict runId={} (was {})", runId, removed.run().status());
        }
    }

    public Optional<RunSnapshot> get(UUID runId) {
        return Optional.ofNullable(cache.get(runId));
    }

    public Collection<RunSnapshot> all() {
        return List.copyOf(cache.values());
    }

    public int size() {
        return cache.size();
    }

    public boolean contains(UUID runId) {
        return cache.containsKey(runId);
    }
}
