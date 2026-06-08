package com.recurrentsolution.trading.application.dto;

/**
 * Response for GET /v1/broker/credentials — saved Kite API credentials for the current user.
 */
public record BrokerCredentialResponse(
        String apiKey,
        String apiSecret
) {}
