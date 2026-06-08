package com.recurrentsolution.trading.application.dto;

/**
 * Auth response returned after signup or login.
 */
public record AuthResponse(
        String accessToken,
        String userId,
        String email,
        String displayName
) {}
