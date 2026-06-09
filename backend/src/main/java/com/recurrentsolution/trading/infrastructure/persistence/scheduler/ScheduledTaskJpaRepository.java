package com.recurrentsolution.trading.infrastructure.persistence.scheduler;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ScheduledTaskJpaRepository extends JpaRepository<ScheduledTaskJpaEntity, UUID> {

    List<ScheduledTaskJpaEntity> findByRunIdAndStatus(UUID runId, String status);

    List<ScheduledTaskJpaEntity> findByStatusAndTriggerTimeLessThanEqual(String status, Instant triggerTime);

    @Modifying
    @Query("UPDATE ScheduledTaskJpaEntity t SET t.status = :status, t.firedAt = :firedAt WHERE t.id = :id")
    void updateStatusAndFiredAt(@Param("id") UUID id, @Param("status") String status, @Param("firedAt") Instant firedAt);

    @Modifying
    @Query("UPDATE ScheduledTaskJpaEntity t SET t.status = 'CANCELLED' WHERE t.runId = :runId AND t.status = 'PENDING'")
    void cancelPendingByRunId(@Param("runId") UUID runId);
}
