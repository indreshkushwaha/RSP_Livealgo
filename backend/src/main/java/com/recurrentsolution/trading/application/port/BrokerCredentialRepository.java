package com.recurrentsolution.trading.application.port;

import com.recurrentsolution.trading.domain.credential.BrokerCredential;

import java.util.Optional;

/**
 * BrokerCredentialRepository — port for per-user broker API credentials.
 */
public interface BrokerCredentialRepository {

    BrokerCredential save(BrokerCredential credential);

    Optional<BrokerCredential> findActiveByUserId(String userId);

    /** Deactivate all active credentials for a user before saving a new one. */
    void deactivateAllByUserId(String userId);
}
