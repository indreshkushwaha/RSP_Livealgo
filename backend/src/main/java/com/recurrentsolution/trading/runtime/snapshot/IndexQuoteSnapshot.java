package com.recurrentsolution.trading.runtime.snapshot;

import java.time.Instant;

/**
 * Live quote snapshot for a benchmark index (NIFTY, SENSEX, VIX, etc.).
 */
public record IndexQuoteSnapshot(
        String label,
        String tradingSymbol,
        Double ltp,
        Instant receivedAt
) {}
