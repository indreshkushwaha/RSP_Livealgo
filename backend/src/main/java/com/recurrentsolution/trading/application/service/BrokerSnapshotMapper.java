package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.application.port.BrokerClient;
import com.recurrentsolution.trading.domain.reconciliation.BrokerOrderSnapshot;
import com.recurrentsolution.trading.domain.reconciliation.BrokerPosition;
import com.recurrentsolution.trading.domain.reconciliation.BrokerStateSnapshot;

import java.time.Instant;
import java.util.List;

/**
 * Maps broker port responses to domain reconciliation snapshots.
 */
public final class BrokerSnapshotMapper {

    private BrokerSnapshotMapper() {}

    public static BrokerStateSnapshot fromBrokerResponses(
            List<BrokerPosition> positions,
            List<BrokerClient.OrderStatusResponse> orders,
            Instant fetchedAt) {
        List<BrokerOrderSnapshot> orderSnapshots = orders.stream()
                .map(BrokerSnapshotMapper::toOrderSnapshot)
                .toList();
        return new BrokerStateSnapshot(positions, orderSnapshots, fetchedAt);
    }

    public static BrokerOrderSnapshot toOrderSnapshot(BrokerClient.OrderStatusResponse response) {
        return new BrokerOrderSnapshot(
                response.brokerOrderId(),
                response.clientTag(),
                response.instrument(),
                response.status(),
                response.filledQuantity(),
                response.averagePrice(),
                response.rejectionReason(),
                response.isBuy());
    }
}
