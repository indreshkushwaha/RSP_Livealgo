package com.recurrentsolution.trading.shared.exception;

/**
 * Root exception for all trading platform errors.
 *
 * <h2>Hierarchy design</h2>
 * All checked and unchecked exceptions in this platform extend this class.
 * This allows catching {@code TradingException} at REST controller advice
 * to produce consistent error responses.
 *
 * <h2>Architecture note</h2>
 * Lives in {@code shared} — not in {@code domain}.
 * Reason: exceptions need to cross layer boundaries (domain throws,
 * interfaces layer catches). {@code shared} is the only layer
 * that all other layers may import.
 */
public class TradingException extends RuntimeException {

    public TradingException(String message) {
        super(message);
    }

    public TradingException(String message, Throwable cause) {
        super(message, cause);
    }
}
