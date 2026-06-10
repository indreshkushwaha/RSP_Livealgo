package com.recurrentsolution.trading.application.port;

import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.order.BrokerOrderStatus;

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
    BrokerOrder save(BrokerOrder brokerOrder);

    /** Find a BrokerOrder by its internal UUID primary key. */
    Optional<BrokerOrder> findById(UUID id);

    /**
     * Find a BrokerOrder by the broker-assigned order ID string.
     * This is the primary lookup path for order update callbacks from Kite.
     */
    Optional<BrokerOrder> findByBrokerOrderId(String brokerOrderId);

    /**
     * Find a BrokerOrder whose internal UUID hex prefix matches the Kite client tag
     * (first 20 hex chars of {@code id} without dashes).
     */
    Optional<BrokerOrder> findByIdHexPrefix(String hexPrefix);

    /**
     * Find all BrokerOrders for a given Run, ordered by placement time ascending.
     * Used by the RunDetailPage API and the reconciliation service.
     */
    List<BrokerOrder> findByRunIdOrderByCreatedAt(UUID runId);

    /**
     * Find all BrokerOrders for a given Leg.
     * A leg may have multiple orders (entry attempt, retry, exit, etc.).
     */
    List<BrokerOrder> findByLegId(UUID legId);

    /**
     * Find all BrokerOrders in the given statuses, across all runs.
     * Used by the reconciliation service to detect stale or stuck orders.
     */
    List<BrokerOrder> findByStatusIn(List<BrokerOrderStatus> statuses);
}
