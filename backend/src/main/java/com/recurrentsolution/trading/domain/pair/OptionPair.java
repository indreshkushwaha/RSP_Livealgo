package com.recurrentsolution.trading.domain.pair;

import com.recurrentsolution.trading.shared.exception.InvalidStateTransitionException;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Groups a short and long leg for one side (CE or PE) of a phase spread.
 */
public class OptionPair {

    private static final Map<PairStatus, Set<PairStatus>> VALID_TRANSITIONS = Map.of(
            PairStatus.PENDING,       EnumSet.of(PairStatus.ACTIVE, PairStatus.CLOSED),
            PairStatus.ACTIVE,        EnumSet.of(PairStatus.CLOSED, PairStatus.FINAL_CLOSED),
            PairStatus.CLOSED,        EnumSet.noneOf(PairStatus.class),
            PairStatus.FINAL_CLOSED,  EnumSet.noneOf(PairStatus.class)
    );

    private final UUID id;
    private final UUID runId;
    private final PairType pairType;
    private PairStatus status;
    private int phase;
    private UUID shortLegId;
    private UUID longLegId;
    private final Instant createdAt;
    private Instant updatedAt;

    private OptionPair(
            UUID id,
            UUID runId,
            PairType pairType,
            PairStatus status,
            int phase,
            UUID shortLegId,
            UUID longLegId,
            Instant createdAt,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id);
        this.runId = Objects.requireNonNull(runId);
        this.pairType = Objects.requireNonNull(pairType);
        this.status = Objects.requireNonNull(status);
        this.phase = phase;
        this.shortLegId = Objects.requireNonNull(shortLegId);
        this.longLegId = Objects.requireNonNull(longLegId);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = Objects.requireNonNull(updatedAt);
    }

    public static OptionPair create(UUID runId, PairType pairType, UUID shortLegId, UUID longLegId) {
        return withId(UUID.randomUUID(), runId, pairType, shortLegId, longLegId);
    }

    public static OptionPair withId(UUID id, UUID runId, PairType pairType, UUID shortLegId, UUID longLegId) {
        Instant now = Instant.now();
        return new OptionPair(
                id,
                runId,
                pairType,
                PairStatus.PENDING,
                0,
                shortLegId,
                longLegId,
                now,
                now
        );
    }

    public static OptionPair reconstitute(
            UUID id,
            UUID runId,
            PairType pairType,
            PairStatus status,
            int phase,
            UUID shortLegId,
            UUID longLegId,
            Instant createdAt,
            Instant updatedAt) {
        return new OptionPair(id, runId, pairType, status, phase, shortLegId, longLegId, createdAt, updatedAt);
    }

    public void transitionTo(PairStatus to) {
        Set<PairStatus> allowed = VALID_TRANSITIONS.getOrDefault(status, EnumSet.noneOf(PairStatus.class));
        if (!allowed.contains(to)) {
            throw new InvalidStateTransitionException(
                    "OptionPair " + id + ": invalid transition " + status + " → " + to);
        }
        this.status = to;
        this.updatedAt = Instant.now();
    }

    public void incrementPhase() {
        this.phase++;
        this.updatedAt = Instant.now();
    }

    public void updateLegRefs(UUID newShortLegId, UUID newLongLegId) {
        this.shortLegId = Objects.requireNonNull(newShortLegId);
        this.longLegId = Objects.requireNonNull(newLongLegId);
        this.updatedAt = Instant.now();
    }

    public UUID id() { return id; }
    public UUID runId() { return runId; }
    public PairType pairType() { return pairType; }
    public PairStatus status() { return status; }
    public int phase() { return phase; }
    public UUID shortLegId() { return shortLegId; }
    public UUID longLegId() { return longLegId; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }
}
