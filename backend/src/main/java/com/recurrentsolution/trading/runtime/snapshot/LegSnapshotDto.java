package com.recurrentsolution.trading.runtime.snapshot;

import com.recurrentsolution.trading.domain.leg.LegStatus;
import com.recurrentsolution.trading.domain.leg.OptionType;

/**
 * Per-leg snapshot pushed over STOMP for live run detail views.
 */
public record LegSnapshotDto(
        String legId,
        String tradingSymbol,
        OptionType optionType,
        double strikePrice,
        String side,
        int quantity,
        Double entryPrice,
        Double ltp,
        Double legPnl,
        LegStatus status
) {}
