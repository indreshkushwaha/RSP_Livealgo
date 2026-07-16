package com.recurrentsolution.trading.application.dto;

import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * RunResponse — full detail view of a Run returned to the REST layer.
 *
 * <h2>Monetary fields as String</h2>
 * All monetary amounts are serialised as {@code String} (not {@code double}).
 * {@code double} is a binary floating-point type and cannot represent 0.1 exactly.
 * The frontend TypeScript code mirrors this — monetary values are {@code string}
 * in {@code domain.ts}. Parsing is done with {@code BigDecimal} at the display layer.
 *
 * <h2>No domain objects leaked</h2>
 * The controller receives a {@code RunResponse}, never a {@link Run}.
 * This means the domain model can be refactored without breaking the API contract.
 */
public record RunResponse(
        UUID      id,
        String    strategyName,
        String    targetInstrument,
        LocalDate expiryDate,
        RunStatus status,
        String    maxLossLimit,
        int       lotSize,
        int       quantityPerLot,
        String    margin,
        String    realisedPnl,
        String    unrealisedPnl,
        String    totalCharges,
        String    netPnl,
        Instant   entryAt,
        Instant   exitAt,
        String    entrySpotPrice,
        String    exitSpotPrice,
        String    failureReason,
        int       recoveryAttempts,
        Instant   createdAt,
        Instant   updatedAt,
        PhaseSpreadConfigResponse configSnapshot
) {
    /** Map a domain Run to a RunResponse. Called by use cases, never by controllers. */
    public static RunResponse from(Run run) {
        return new RunResponse(
            run.id(),
            run.strategyName(),
            run.targetInstrument(),
            run.expiryDate(),
            run.status(),
            run.maxLossLimit().amount().toPlainString(),
            run.lotSize(),
            run.quantityPerLot(),
            run.margin() != null ? run.margin().amount().toPlainString() : null,
            run.realisedPnl().amount().toPlainString(),
            run.unrealisedPnl().amount().toPlainString(),
            run.totalCharges().amount().toPlainString(),
            run.netPnl().amount().toPlainString(),
            run.entryAt(),
            run.exitAt(),
            run.entrySpotPrice() != null ? run.entrySpotPrice().amount().toPlainString() : null,
            run.exitSpotPrice()  != null ? run.exitSpotPrice().amount().toPlainString()  : null,
            run.failureReason(),
            run.recoveryAttempts(),
            run.createdAt(),
            run.updatedAt(),
            run.configSnapshot() != null ? PhaseSpreadConfigResponse.from(run.configSnapshot()) : null
        );
    }
}
