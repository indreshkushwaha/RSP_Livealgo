package com.recurrentsolution.trading.infrastructure.persistence.credential;

import com.recurrentsolution.trading.application.port.BrokerCredentialRepository;
import com.recurrentsolution.trading.domain.common.BrokerType;
import com.recurrentsolution.trading.domain.credential.BrokerCredential;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public class BrokerCredentialPersistenceAdapter implements BrokerCredentialRepository {

    private final BrokerCredentialJpaRepository credentialRepo;

    public BrokerCredentialPersistenceAdapter(BrokerCredentialJpaRepository credentialRepo) {
        this.credentialRepo = credentialRepo;
    }

    @Override @Transactional
    public BrokerCredential save(BrokerCredential credential) {
        return toDomain(credentialRepo.save(toEntity(credential)));
    }

    @Override @Transactional(readOnly = true)
    public Optional<BrokerCredential> findActiveByUserId(String userId) {
        return credentialRepo.findByUserIdAndActiveTrue(userId).map(this::toDomain);
    }

    @Override @Transactional
    public void deactivateAllByUserId(String userId) {
        credentialRepo.deactivateAllByUserId(userId);
    }

    private BrokerCredentialJpaEntity toEntity(BrokerCredential c) {
        BrokerCredentialJpaEntity e = new BrokerCredentialJpaEntity();
        e.setId(c.id());
        e.setUserId(c.userId());
        e.setBrokerType(c.brokerType().name());
        e.setApiKey(c.apiKey());
        e.setApiSecret(c.apiSecret());
        e.setActive(c.active());
        e.setCreatedAt(c.createdAt());
        e.setUpdatedAt(c.updatedAt());
        return e;
    }

    private BrokerCredential toDomain(BrokerCredentialJpaEntity e) {
        return BrokerCredential.reconstitute(
            e.getId(),
            e.getUserId(),
            BrokerType.valueOf(e.getBrokerType()),
            e.getApiKey(),
            e.getApiSecret(),
            e.isActive(),
            e.getCreatedAt(),
            e.getUpdatedAt()
        );
    }
}
