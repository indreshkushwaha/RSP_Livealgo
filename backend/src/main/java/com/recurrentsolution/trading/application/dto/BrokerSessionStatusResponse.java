package com.recurrentsolution.trading.application.dto;

import java.time.Instant;

/**
 * Response for GET /v1/broker/session — connection status without exposing tokens.
 */
public record BrokerSessionStatusResponse(
        boolean connected,
        String  brokerAccountId,
        Instant expiryTime
) {}
