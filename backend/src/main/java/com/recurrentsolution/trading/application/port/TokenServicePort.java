package com.recurrentsolution.trading.application.port;

import com.recurrentsolution.trading.domain.user.AppUser;

/**
 * TokenServicePort — issue and validate JWT access tokens.
 */
public interface TokenServicePort {

    String generateToken(AppUser user);

    AuthenticatedUser parseToken(String token);

    record AuthenticatedUser(
            String userId,
            String email,
            String displayName
    ) {}
}
