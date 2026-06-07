package com.recurrentsolution.trading.shared.exception;

/**
 * Thrown when a request is invalid — missing required fields,
 * conflicting parameters, or business rule violations.
 *
 * <h2>REST mapping</h2>
 * The global exception handler maps this to HTTP 400 (Bad Request).
 */
public class InvalidRequestException extends TradingException {

    public InvalidRequestException(String message) {
        super(message);
    }

    public InvalidRequestException(String field, String reason) {
        super("Invalid value for '" + field + "': " + reason);
    }
}
