package com.recurrentsolution.trading.runtime.snapshot;

import com.recurrentsolution.trading.domain.run.RunStatus;

import java.time.Instant;
import java.util.List;

/**
 * Per-run snapshot pushed over STOMP for live P&amp;L updates.
 */
public record RunSnapshotDto(
        String runId,
        RunStatus status,
        double realisedPnl,
        double unrealisedPnl,
        double totalPnl,
        List<LegSnapshotDto> legs,
        Instant lastUpdatedAt
) {}
