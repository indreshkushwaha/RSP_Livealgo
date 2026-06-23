package com.recurrentsolution.trading.application.dto;

import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.leg.LegStatus;
import com.recurrentsolution.trading.domain.leg.OptionType;
import com.recurrentsolution.trading.domain.pair.PairRole;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Detail view of a single Leg. Monetary values serialised as String. */
public record LegResponse(
        UUID       id,
        UUID       runId,
        int        legNumber,
        long       instrumentToken,
        String     tradingSymbol,
        String     exchange,
        OptionType optionType,
        String     side,
        int        quantity,
        String     strikePrice,
        LocalDate  expiryDate,
        LegStatus  status,
        String     entryPrice,
        String     exitPrice,
        Instant    entryAt,
        Instant    exitAt,
        String     legPnl,
        Instant    createdAt,
        UUID       pairId,
        PairRole   pairRole
) {
    public static LegResponse from(Leg leg) {
        return new LegResponse(
            leg.id(),
            leg.runId(),
            leg.legNumber(),
            leg.instrument().token(),
            leg.instrument().tradingSymbol(),
            leg.instrument().exchange(),
            leg.optionType(),
            leg.side(),
            leg.quantity(),
            leg.strikePrice().amount().toPlainString(),
            leg.expiryDate(),
            leg.status(),
            leg.entryPrice() != null ? leg.entryPrice().amount().toPlainString() : null,
            leg.exitPrice()  != null ? leg.exitPrice().amount().toPlainString()  : null,
            leg.entryAt(),
            leg.exitAt(),
            leg.legPnl()     != null ? leg.legPnl().amount().toPlainString()     : null,
            leg.createdAt(),
            leg.pairId(),
            leg.pairRole()
        );
    }
}
