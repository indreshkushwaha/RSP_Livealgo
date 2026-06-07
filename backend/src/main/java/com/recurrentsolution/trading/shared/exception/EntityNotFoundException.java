package com.recurrentsolution.trading.shared.exception;

/**
 * Thrown when a required entity (Run, Leg, BrokerOrder, BrokerSession) is not found
 * in the database or in an in-memory registry.
 *
 * <h2>REST mapping</h2>
 * The global exception handler maps this to HTTP 404.
 *
 * <h2>Usage</h2>
 * <pre>
 *   runRepository.findById(runId)
 *       .orElseThrow(() -> new EntityNotFoundException("Run", runId));
 * </pre>
 */
public class EntityNotFoundException extends TradingException {

    public EntityNotFoundException(String entityType, Object id) {
        super(entityType + " not found with id: " + id);
    }

    public EntityNotFoundException(String message) {
        super(message);
    }
}
