package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.order.BrokerOrderStatus;
import com.recurrentsolution.trading.domain.order.ClientOrderTag;
import com.recurrentsolution.trading.domain.reconciliation.BrokerOrderSnapshot;
import com.recurrentsolution.trading.domain.reconciliation.Mismatch;
import com.recurrentsolution.trading.domain.reconciliation.MismatchType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Compares application {@link BrokerOrder} records against broker-reported orders.
 *
 * <p>Only algo-placed orders participate: broker rows without a client tag (manual Kite
 * orders) and tags that do not belong to this run are ignored.</p>
 */
public class OrderComparator {

    public List<Mismatch> compare(List<BrokerOrder> appOrders, List<BrokerOrderSnapshot> brokerOrders) {
        List<Mismatch> mismatches = new ArrayList<>();

        Set<String> algoClientTags = appOrders.stream()
                .map(o -> ClientOrderTag.fromOrderId(o.id()))
                .collect(Collectors.toSet());

        List<BrokerOrderSnapshot> algoBrokerOrders = brokerOrders.stream()
                .filter(b -> isAlgoOrderForRun(b, algoClientTags))
                .toList();

        Map<String, BrokerOrderSnapshot> brokerById = new HashMap<>();
        for (BrokerOrderSnapshot snap : algoBrokerOrders) {
            brokerById.put(snap.brokerOrderId(), snap);
        }

        Set<String> knownBrokerIds = appOrders.stream()
                .map(BrokerOrder::brokerOrderId)
                .filter(id -> id != null && !id.isBlank())
                .collect(Collectors.toSet());

        for (BrokerOrder order : appOrders) {
            if (order.status() == BrokerOrderStatus.PENDING_PLACEMENT
                    || order.status() == BrokerOrderStatus.PLACEMENT_FAILED) {
                mismatches.add(Mismatch.forOrder(
                        MismatchType.ORDER_STATUS_MISMATCH,
                        "Order " + order.id() + " in " + order.status()
                                + " — verify via client tag",
                        order.brokerOrderId()));
                continue;
            }

            if (order.brokerOrderId() == null) continue;

            BrokerOrderSnapshot broker = brokerById.get(order.brokerOrderId());
            if (broker == null) {
                if (!order.isTerminal()) {
                    mismatches.add(Mismatch.forOrder(
                            MismatchType.ORDER_STATUS_MISMATCH,
                            "Order " + order.brokerOrderId() + " not found at broker",
                            order.brokerOrderId()));
                }
                continue;
            }

            if (!statusAligned(order, broker)) {
                mismatches.add(Mismatch.forOrder(
                        MismatchType.ORDER_STATUS_MISMATCH,
                        "Order " + order.brokerOrderId() + " app status " + order.status()
                                + " vs broker " + broker.status(),
                        order.brokerOrderId()));
            }

            if (broker.filledQuantity() > order.filledQuantity()) {
                mismatches.add(Mismatch.forOrder(
                        MismatchType.ORDER_STATUS_MISMATCH,
                        "Order " + order.brokerOrderId() + " fill qty app="
                                + order.filledQuantity() + " broker=" + broker.filledQuantity(),
                        order.brokerOrderId()));
            }
        }

        for (BrokerOrderSnapshot broker : algoBrokerOrders) {
            if (!knownBrokerIds.contains(broker.brokerOrderId())) {
                mismatches.add(Mismatch.forOrder(
                        MismatchType.EXTRA_ORDER,
                        "Algo order " + broker.brokerOrderId() + " not tracked in application",
                        broker.brokerOrderId()));
            }
        }

        return mismatches;
    }

    static boolean isAlgoOrderForRun(BrokerOrderSnapshot broker, Set<String> algoClientTags) {
        if (broker.clientTag() == null || broker.clientTag().isBlank()) {
            return false;
        }
        return algoClientTags.contains(broker.clientTag().trim());
    }

    private static boolean statusAligned(BrokerOrder order, BrokerOrderSnapshot broker) {
        if (order.isTerminal() && isBrokerTerminal(broker.status())) {
            return mapBrokerTerminal(broker.status()) == order.status();
        }
        if (order.isTerminal()) return false;

        String kite = broker.status() == null ? "" : broker.status().toUpperCase();
        return switch (kite) {
            case "COMPLETE" -> order.status() == BrokerOrderStatus.COMPLETE;
            case "REJECTED" -> order.status() == BrokerOrderStatus.REJECTED;
            case "CANCELLED" -> order.status() == BrokerOrderStatus.CANCELLED;
            case "UPDATE", "OPEN" -> order.status() == BrokerOrderStatus.OPEN
                    || order.status() == BrokerOrderStatus.PARTIAL;
            default -> true;
        };
    }

    private static boolean isBrokerTerminal(String status) {
        if (status == null) return false;
        return switch (status.toUpperCase()) {
            case "COMPLETE", "REJECTED", "CANCELLED" -> true;
            default -> false;
        };
    }

    private static BrokerOrderStatus mapBrokerTerminal(String status) {
        return switch (status.toUpperCase()) {
            case "COMPLETE" -> BrokerOrderStatus.COMPLETE;
            case "REJECTED" -> BrokerOrderStatus.REJECTED;
            case "CANCELLED" -> BrokerOrderStatus.CANCELLED;
            default -> BrokerOrderStatus.OPEN;
        };
    }
}
