package com.recurrentsolution.trading.infrastructure.persistence.session;

import com.recurrentsolution.trading.application.port.BrokerSessionRepository;
import com.recurrentsolution.trading.domain.common.BrokerName;
import com.recurrentsolution.trading.domain.session.BrokerSession;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public class BrokerSessionPersistenceAdapter implements BrokerSessionRepository {

    private final BrokerSessionJpaRepository sessionRepo;

    public BrokerSessionPersistenceAdapter(BrokerSessionJpaRepository sessionRepo) {
        this.sessionRepo = sessionRepo;
    }

    @Override @Transactional
    public BrokerSession save(BrokerSession session) {
        return toDomain(sessionRepo.save(toEntity(session)));
    }

    @Override @Transactional(readOnly = true)
    public Optional<BrokerSession> findActiveSession() {
        return sessionRepo.findByIsActiveTrue().map(this::toDomain);
    }

    @Override @Transactional
    public void deactivateAllSessions() {
        sessionRepo.deactivateAllSessions();
    }

    // ── Mapping ──────────────────────────────────────────────────────────

    private BrokerSessionJpaEntity toEntity(BrokerSession s) {
        BrokerSessionJpaEntity e = new BrokerSessionJpaEntity();
        e.setId(s.id());
        e.setBrokerName(s.brokerName().name());
        e.setApiKey(s.apiKey());
        e.setAccessToken(s.accessToken());
        e.setPublicToken(s.publicToken());
        e.setBrokerUserId(s.brokerUserId());
        e.setBrokerUsername(s.brokerUsername());
        e.setActive(s.isActive());
        e.setTokenExpiry(s.tokenExpiry());
        e.setCreatedAt(s.createdAt());
        e.setUpdatedAt(s.updatedAt());
        return e;
    }

    private BrokerSession toDomain(BrokerSessionJpaEntity e) {
        return BrokerSession.reconstitute(
            e.getId(),
            BrokerName.valueOf(e.getBrokerName()),
            e.getApiKey(), e.getAccessToken(), e.getPublicToken(),
            e.getBrokerUserId(), e.getBrokerUsername(),
            e.isActive(), e.getTokenExpiry(),
            e.getCreatedAt(), e.getUpdatedAt()
        );
    }
}
