package com.recurrentsolution.trading.runtime.snapshot;

import java.time.Instant;
import java.util.List;

/**
 * System-wide dashboard snapshot pushed to {@code /topic/dashboard} every 500ms.
 */
public record DashboardSnapshotDto(
        double totalRealisedPnl,
        double totalUnrealisedPnl,
        double totalPnl,
        int activeRunCount,
        int totalRunCount,
        boolean brokerConnected,
        boolean marketDataConnected,
        Instant lastReconciliationAt,
        List<RunSnapshotDto> runs,
        List<IndexQuoteSnapshot> indices,
        Instant generatedAt
) {}
