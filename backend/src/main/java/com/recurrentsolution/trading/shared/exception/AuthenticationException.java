package com.recurrentsolution.trading.shared.exception;

/**
 * Thrown when login fails or a JWT is invalid / expired.
 */
public class AuthenticationException extends TradingException {

    public AuthenticationException(String message) {
        super(message);
    }
}
