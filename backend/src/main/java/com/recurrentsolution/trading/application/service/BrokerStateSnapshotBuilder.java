package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.application.port.BrokerClient;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.reconciliation.BrokerPosition;
import com.recurrentsolution.trading.domain.reconciliation.BrokerStateSnapshot;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

import java.util.stream.Collectors;

/**
 * Fetches broker positions and orders scoped to a run's instruments.
 */
@Component
public class BrokerStateSnapshotBuilder {

    private final BrokerClient brokerClient;

    public BrokerStateSnapshotBuilder(BrokerClient brokerClient) {
        this.brokerClient = brokerClient;
    }

    public BrokerStateSnapshot buildForLegs(List<Leg> legs) {
        List<Instrument> instruments = legs.stream()
                .map(Leg::instrument)
                .distinct()
                .toList();

        // Fetch orders before positions so both views are as close in time as possible.
        var brokerOrders = brokerClient.fetchOrdersForInstruments(instruments);
        Instant fetchedAt = Instant.now();

        Set<Long> tokens = legs.stream()
                .map(l -> l.instrument().token())
                .collect(Collectors.toSet());

        List<BrokerPosition> allPositions = brokerClient.fetchPositions();
        List<BrokerPosition> scopedPositions = allPositions.stream()
                .filter(p -> tokens.contains(p.token()))
                .toList();

        return BrokerSnapshotMapper.fromBrokerResponses(scopedPositions, brokerOrders, fetchedAt);
    }
}
