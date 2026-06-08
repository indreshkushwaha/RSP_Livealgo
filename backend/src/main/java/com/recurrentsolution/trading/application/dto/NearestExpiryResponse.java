package com.recurrentsolution.trading.application.dto;

import java.time.LocalDate;

public record NearestExpiryResponse(
        String instrument,
        LocalDate expiryDate,
        long daysToExpiry
) {

    public static NearestExpiryResponse of(String instrument, LocalDate expiryDate, long daysToExpiry) {
        return new NearestExpiryResponse(instrument, expiryDate, daysToExpiry);
    }
}
