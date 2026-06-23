package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.leg.LegStatus;
import com.recurrentsolution.trading.domain.reconciliation.BrokerPosition;
import com.recurrentsolution.trading.domain.reconciliation.Mismatch;
import com.recurrentsolution.trading.domain.reconciliation.MismatchType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Compares expected leg positions against broker net positions (token + side + quantity).
 */
public class PositionComparator {

    public List<Mismatch> compare(List<Leg> legs, List<BrokerPosition> brokerPositions) {
        Set<Long> runTokens = legs.stream()
                .map(l -> l.instrument().token())
                .collect(Collectors.toSet());

        Map<String, BrokerPosition> brokerByKey = new HashMap<>();
        for (BrokerPosition pos : brokerPositions) {
            if (!runTokens.contains(pos.token())) continue;
            brokerByKey.put(pos.positionKey(), pos);
        }

        List<Mismatch> mismatches = new ArrayList<>();

        // Process legs that expect an open position before zero-expectation (closed/pending)
        // legs. After a roll re-uses a strike a previously-closed leg held, both legs share the
        // same token:side key but the broker reports a single net position. Matching the active
        // leg first lets it claim that position, so the stale closed leg no longer triggers a
        // false EXTRA_POSITION / POSITION_MISSING pair.
        List<Leg> ordered = new ArrayList<>(legs);
        ordered.sort(Comparator.comparingInt(l -> expectedPosition(l).quantity() > 0 ? 0 : 1));

        for (Leg leg : ordered) {
            ExpectedPosition expected = expectedPosition(leg);
            String key = leg.instrument().token() + ":" + expected.side();
            BrokerPosition broker = brokerByKey.remove(key);

            if (expected.quantity() == 0) {
                if (broker != null) {
                    mismatches.add(Mismatch.forLeg(
                            MismatchType.EXTRA_POSITION,
                            "Broker has " + broker.side() + " " + broker.quantity()
                                    + " on " + leg.instrument().tradingSymbol()
                                    + " but leg is " + leg.status(),
                            leg.id()));
                }
                continue;
            }

            if (broker == null) {
                if (leg.status().isOpen()) {
                    mismatches.add(Mismatch.forLeg(
                            MismatchType.POSITION_MISSING,
                            "Leg " + leg.instrument().tradingSymbol() + " expects "
                                    + expected.side() + " " + expected.quantity()
                                    + " but broker has no position",
                            leg.id()));
                }
                continue;
            }

            if (!expected.side().equalsIgnoreCase(broker.side())) {
                mismatches.add(Mismatch.forLeg(
                        MismatchType.DIRECTION_MISMATCH,
                        "Leg expects " + expected.side() + " but broker reports " + broker.side()
                                + " on " + leg.instrument().tradingSymbol(),
                        leg.id()));
                continue;
            }

            if (broker.quantity() != expected.quantity()) {
                mismatches.add(Mismatch.forLeg(
                        MismatchType.QUANTITY_MISMATCH,
                        "Leg expects qty " + expected.quantity() + " but broker has "
                                + broker.quantity() + " on " + leg.instrument().tradingSymbol(),
                        leg.id()));
            }
        }

        for (BrokerPosition orphan : brokerByKey.values()) {
            mismatches.add(Mismatch.of(
                    MismatchType.EXTRA_POSITION,
                    "Broker position " + orphan.side() + " " + orphan.quantity()
                            + " on token " + orphan.token() + " not matched to any open leg"));
        }

        return mismatches;
    }

    private static ExpectedPosition expectedPosition(Leg leg) {
        return switch (leg.status()) {
            case ACTIVE, EXIT_ORDERED -> new ExpectedPosition(leg.side(), leg.quantity());
            case PENDING, ENTRY_ORDERED, CLOSED, FAILED -> new ExpectedPosition(leg.side(), 0);
        };
    }

    private record ExpectedPosition(String side, int quantity) {}
}
