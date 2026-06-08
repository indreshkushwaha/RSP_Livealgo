package com.recurrentsolution.trading.application.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Request body for saving a user's Zerodha API credentials.
 */
public record SaveCredentialRequest(
        @NotBlank(message = "apiKey must not be blank")
        String apiKey,

        @NotBlank(message = "apiSecret must not be blank")
        String apiSecret
) {}
