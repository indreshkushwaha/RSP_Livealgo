package com.recurrentsolution.trading.infrastructure.persistence.session;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BrokerSessionJpaRepository extends JpaRepository<BrokerSessionJpaEntity, UUID> {

    Optional<BrokerSessionJpaEntity> findByIsActiveTrue();

    Optional<BrokerSessionJpaEntity> findByUserIdAndIsActiveTrue(String userId);

    List<BrokerSessionJpaEntity> findAllByIsActiveTrue();

    @Modifying
    @Query("UPDATE BrokerSessionJpaEntity s SET s.isActive = false, s.updatedAt = CURRENT_TIMESTAMP WHERE s.isActive = true")
    void deactivateAllSessions();

    @Modifying
    @Query("UPDATE BrokerSessionJpaEntity s SET s.isActive = false, s.updatedAt = CURRENT_TIMESTAMP WHERE s.userId = :userId AND s.isActive = true")
    void deactivateAllByUserId(@Param("userId") String userId);
}
