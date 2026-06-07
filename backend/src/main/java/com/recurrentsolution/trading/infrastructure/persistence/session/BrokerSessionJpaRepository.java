package com.recurrentsolution.trading.infrastructure.persistence.session;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface BrokerSessionJpaRepository extends JpaRepository<BrokerSessionJpaEntity, UUID> {

    Optional<BrokerSessionJpaEntity> findByIsActiveTrue();

    @Modifying
    @Query("UPDATE BrokerSessionJpaEntity s SET s.isActive = false WHERE s.isActive = true")
    void deactivateAllSessions();
}
