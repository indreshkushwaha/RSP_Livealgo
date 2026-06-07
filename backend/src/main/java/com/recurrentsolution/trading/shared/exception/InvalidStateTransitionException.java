package com.recurrentsolution.trading.shared.exception;

/**
 * Thrown when a state machine transition is illegal.
 *
 * Examples:
 * <ul>
 *   <li>Attempting to ACTIVE a Run that is already COMPLETED</li>
 *   <li>Attempting to place an entry order for a leg that is already ACTIVE</li>
 *   <li>Attempting to square off a run that is AWAITING_ENTRY</li>
 * </ul>
 *
 * <h2>REST mapping</h2>
 * The global exception handler maps this to HTTP 409 (Conflict).
 */
public class InvalidStateTransitionException extends TradingException {

    public InvalidStateTransitionException(String entityType, Object currentState, Object targetState) {
        super(String.format(
                "Invalid state transition for %s: cannot move from %s to %s",
                entityType, currentState, targetState
        ));
    }

    public InvalidStateTransitionException(String message) {
        super(message);
    }
}
