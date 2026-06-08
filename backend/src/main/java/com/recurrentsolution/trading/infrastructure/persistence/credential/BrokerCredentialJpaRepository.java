package com.recurrentsolution.trading.infrastructure.persistence.credential;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface BrokerCredentialJpaRepository extends JpaRepository<BrokerCredentialJpaEntity, UUID> {

    Optional<BrokerCredentialJpaEntity> findByUserIdAndActiveTrue(String userId);

    @Modifying
    @Query("UPDATE BrokerCredentialJpaEntity c SET c.active = false, c.updatedAt = CURRENT_TIMESTAMP WHERE c.userId = :userId AND c.active = true")
    void deactivateAllByUserId(@Param("userId") String userId);
}
