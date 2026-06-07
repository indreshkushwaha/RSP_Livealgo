package com.recurrentsolution.trading.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * BrokerOrderRepository — port for persisting and querying BrokerOrder records.
 *
 * <p>Every order sent to the broker is recorded here before it is placed,
 * and updated when the fill/reject callback arrives. The table is write-heavy
 * and serves as the authoritative order ledger.</p>
 */
public interface BrokerOrderRepository {

    /** Persist or update a BrokerOrder. */
    <T> T save(T brokerOrder);

    /** Find a BrokerOrder by its internal UUID primary key. */
    <T> Optional<T> findById(UUID id);

    /**
     * Find a BrokerOrder by the broker-assigned order ID string.
     * This is the primary lookup path for order update callbacks from Kite.
     */
    <T> Optional<T> findByBrokerOrderId(String brokerOrderId);

    /**
     * Find all BrokerOrders for a given Run, ordered by placement time.
     * Used by the RunDetailPage API and the reconciliation service.
     */
    <T> List<T> findByRunIdOrderByPlacedAt(UUID runId);

    /**
     * Find all BrokerOrders for a given Leg.
     * A leg may have multiple orders (entry attempt, retry, exit, etc.).
     */
    <T> List<T> findByLegId(UUID legId);

    /**
     * Find all BrokerOrders in PENDING or OPEN status, across all runs.
     * Used by the reconciliation service to detect stale orders.
     */
    <T> List<T> findByStatusIn(List<String> statuses);
}
