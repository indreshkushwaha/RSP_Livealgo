package com.recurrentsolution.trading.domain.pair;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Groups a short and long leg for one side (CE or PE) of a phase spread.
 */
public class OptionPair {

    private final UUID id;
    private final UUID runId;
    private final PairType pairType;
    private PairStatus status;
    private final int phase;
    private final UUID shortLegId;
    private final UUID longLegId;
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
