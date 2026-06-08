package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.BrokerLoginUrlResponse;
import com.recurrentsolution.trading.application.port.BrokerAuthenticationPort;
import com.recurrentsolution.trading.application.port.BrokerCredentialRepository;
import com.recurrentsolution.trading.domain.credential.BrokerCredential;
import com.recurrentsolution.trading.shared.exception.EntityNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Objects;

/**
 * GenerateBrokerLoginUrlUseCase — build the Zerodha login URL from stored credentials.
 */
@Service
public class GenerateBrokerLoginUrlUseCase {

    private final BrokerCredentialRepository credentialRepository;
    private final BrokerAuthenticationPort brokerAuthenticationPort;

    public GenerateBrokerLoginUrlUseCase(
            BrokerCredentialRepository credentialRepository,
            BrokerAuthenticationPort brokerAuthenticationPort) {
        this.credentialRepository = Objects.requireNonNull(credentialRepository);
        this.brokerAuthenticationPort = Objects.requireNonNull(brokerAuthenticationPort);
    }

    public BrokerLoginUrlResponse execute(String userId) {
        Objects.requireNonNull(userId, "userId must not be null");

        BrokerCredential credential = credentialRepository.findActiveByUserId(userId)
            .orElseThrow(() -> new EntityNotFoundException(
                "No active broker credentials found for user. Save credentials first."));

        String loginUrl = brokerAuthenticationPort.generateLoginUrl(credential.apiKey());
        return new BrokerLoginUrlResponse(loginUrl);
    }
}
