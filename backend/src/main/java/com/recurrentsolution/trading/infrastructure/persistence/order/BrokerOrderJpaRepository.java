package com.recurrentsolution.trading.infrastructure.persistence.order;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BrokerOrderJpaRepository extends JpaRepository<BrokerOrderJpaEntity, UUID> {

    Optional<BrokerOrderJpaEntity> findByBrokerOrderId(String brokerOrderId);

    List<BrokerOrderJpaEntity> findByRunIdOrderByCreatedAtAsc(UUID runId);

    List<BrokerOrderJpaEntity> findByLegId(UUID legId);

    List<BrokerOrderJpaEntity> findByOrderStatusIn(List<String> statuses);
}
