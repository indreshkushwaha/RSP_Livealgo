package com.recurrentsolution.trading.infrastructure.persistence.order;

import com.recurrentsolution.trading.application.port.BrokerOrderRepository;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.order.BrokerOrderStatus;
import com.recurrentsolution.trading.domain.order.OrderType;
import com.recurrentsolution.trading.domain.order.ProductType;
import com.recurrentsolution.trading.domain.common.TransactionSide;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class BrokerOrderPersistenceAdapter implements BrokerOrderRepository {

    private final BrokerOrderJpaRepository orderRepo;

    public BrokerOrderPersistenceAdapter(BrokerOrderJpaRepository orderRepo) {
        this.orderRepo = orderRepo;
    }

    @Override @Transactional
    public BrokerOrder save(BrokerOrder order) {
        return toDomain(orderRepo.save(toEntity(order)));
    }

    @Override @Transactional(readOnly = true)
    public Optional<BrokerOrder> findById(UUID id) {
        return orderRepo.findById(id).map(this::toDomain);
    }

    @Override @Transactional(readOnly = true)
    public Optional<BrokerOrder> findByBrokerOrderId(String brokerOrderId) {
        return orderRepo.findByBrokerOrderId(brokerOrderId).map(this::toDomain);
    }

    @Override @Transactional(readOnly = true)
    public Optional<BrokerOrder> findByIdHexPrefix(String hexPrefix) {
        if (hexPrefix == null || hexPrefix.isBlank()) {
            return Optional.empty();
        }
        return orderRepo.findFirstByIdHexPrefix(hexPrefix.trim()).map(this::toDomain);
    }

    @Override @Transactional(readOnly = true)
    public List<BrokerOrder> findByRunIdOrderByCreatedAt(UUID runId) {
        return orderRepo.findByRunIdOrderByCreatedAtAsc(runId).stream().map(this::toDomain).toList();
    }

    @Override @Transactional(readOnly = true)
    public List<BrokerOrder> findByLegId(UUID legId) {
        return orderRepo.findByLegId(legId).stream().map(this::toDomain).toList();
    }

    @Override @Transactional(readOnly = true)
    public List<BrokerOrder> findByStatusIn(List<BrokerOrderStatus> statuses) {
        List<String> names = statuses.stream().map(Enum::name).toList();
        return orderRepo.findByOrderStatusIn(names).stream().map(this::toDomain).toList();
    }

    // ── Mapping ──────────────────────────────────────────────────────────

    private BrokerOrderJpaEntity toEntity(BrokerOrder o) {
        BrokerOrderJpaEntity e = new BrokerOrderJpaEntity();
        e.setId(o.id());
        e.setVersion(o.version());
        e.setRunId(o.runId());
        e.setLegId(o.legId());
        e.setBrokerOrderId(o.brokerOrderId());
        e.setInstrumentToken(o.instrument().token());
        e.setTradingSymbol(o.instrument().tradingSymbol());
        e.setExchange(o.instrument().exchange());
        e.setOrderType(o.orderType().name());
        e.setProductType(o.productType().name());
        e.setTransactionType(o.transactionSide().name());
        e.setQuantity(o.quantity());
        e.setFilledQuantity(o.filledQuantity());
        e.setPendingQuantity(o.pendingQuantity());
        e.setCancelledQuantity(o.cancelledQuantity());
        e.setLimitPrice(o.limitPrice());
        e.setAveragePrice(o.averagePrice());
        e.setOrderStatus(o.status().name());
        e.setEntryOrder(o.isEntryOrder());
        e.setExitOrder(o.isExitOrder());
        e.setStatusMessage(o.statusMessage());
        e.setPlacedAt(o.placedAt());
        e.setBrokerTimestamp(o.brokerTimestamp());
        e.setFilledAt(o.filledAt());
        e.setCreatedAt(o.createdAt());
        e.setUpdatedAt(o.updatedAt());
        return e;
    }

    private BrokerOrder toDomain(BrokerOrderJpaEntity e) {
        Instrument instrument = Instrument.of(e.getInstrumentToken(), e.getTradingSymbol(), e.getExchange());
        return BrokerOrder.reconstitute(
            e.getId(), e.getRunId(), e.getLegId(), e.getBrokerOrderId(),
            instrument,
            OrderType.valueOf(e.getOrderType()),
            ProductType.valueOf(e.getProductType()),
            TransactionSide.valueOf(e.getTransactionType()),
            e.getQuantity(), e.getLimitPrice(),
            e.isEntryOrder(), e.isExitOrder(),
            e.getFilledQuantity(), e.getPendingQuantity(), e.getCancelledQuantity(),
            e.getAveragePrice(),
            BrokerOrderStatus.valueOf(e.getOrderStatus()),
            e.getStatusMessage(),
            e.getPlacedAt(), e.getBrokerTimestamp(), e.getFilledAt(),
            e.getCreatedAt(), e.getUpdatedAt(),
            e.getVersion() != null ? e.getVersion() : 0L
        );
    }
}
