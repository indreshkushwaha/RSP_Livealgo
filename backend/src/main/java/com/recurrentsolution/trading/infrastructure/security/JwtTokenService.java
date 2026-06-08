package com.recurrentsolution.trading.infrastructure.security;

import com.recurrentsolution.trading.application.port.TokenServicePort;
import com.recurrentsolution.trading.domain.user.AppUser;
import com.recurrentsolution.trading.infrastructure.config.AuthProperties;
import com.recurrentsolution.trading.shared.exception.AuthenticationException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

/**
 * JWT token issuance and validation using HS256.
 */
@Component
public class JwtTokenService implements TokenServicePort {

    private final SecretKey secretKey;
    private final long expiryHours;

    public JwtTokenService(AuthProperties authProperties) {
        byte[] keyBytes = authProperties.jwtSecret().getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("app.auth.jwt-secret must be at least 32 characters");
        }
        this.secretKey = Keys.hmacShaKeyFor(keyBytes);
        this.expiryHours = authProperties.jwtExpiryHours();
    }

    @Override
    public String generateToken(AppUser user) {
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(expiryHours * 3600);

        return Jwts.builder()
            .subject(user.userId())
            .claim("email", user.email())
            .claim("displayName", user.displayName())
            .issuedAt(Date.from(now))
            .expiration(Date.from(expiry))
            .signWith(secretKey)
            .compact();
    }

    @Override
    public AuthenticatedUser parseToken(String token) {
        try {
            Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

            return new AuthenticatedUser(
                claims.getSubject(),
                claims.get("email", String.class),
                claims.get("displayName", String.class)
            );
        } catch (Exception e) {
            throw new AuthenticationException("Invalid or expired access token");
        }
    }
}
