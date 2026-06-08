package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.BrokerCredentialResponse;
import com.recurrentsolution.trading.application.port.BrokerCredentialRepository;
import com.recurrentsolution.trading.domain.credential.BrokerCredential;
import com.recurrentsolution.trading.shared.exception.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * GetBrokerCredentialUseCase — return saved Kite API credentials for the settings UI.
 */
@Service
public class GetBrokerCredentialUseCase {

    private final BrokerCredentialRepository credentialRepository;

    public GetBrokerCredentialUseCase(BrokerCredentialRepository credentialRepository) {
        this.credentialRepository = Objects.requireNonNull(credentialRepository);
    }

    @Transactional(readOnly = true)
    public BrokerCredentialResponse execute(String userId) {
        Objects.requireNonNull(userId, "userId must not be null");

        BrokerCredential credential = credentialRepository.findActiveByUserId(userId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "No broker credentials found. Save your API key and secret first."));

        return new BrokerCredentialResponse(
                credential.apiKey(),
                credential.apiSecret()
        );
    }
}
