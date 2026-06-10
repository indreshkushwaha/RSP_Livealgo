package com.recurrentsolution.trading.infrastructure.persistence.order;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BrokerOrderJpaRepository extends JpaRepository<BrokerOrderJpaEntity, UUID> {

    Optional<BrokerOrderJpaEntity> findByBrokerOrderId(String brokerOrderId);

    @Query(value = """
            SELECT * FROM broker_order
            WHERE replace(cast(id as text), '-', '') LIKE :prefix || '%'
            ORDER BY CASE WHEN order_status IN ('PENDING_PLACEMENT', 'OPEN') THEN 0 ELSE 1 END
            LIMIT 1
            """, nativeQuery = true)
    Optional<BrokerOrderJpaEntity> findFirstByIdHexPrefix(@Param("prefix") String prefix);

    List<BrokerOrderJpaEntity> findByRunIdOrderByCreatedAtAsc(UUID runId);

    List<BrokerOrderJpaEntity> findByLegId(UUID legId);

    List<BrokerOrderJpaEntity> findByOrderStatusIn(List<String> statuses);
}
