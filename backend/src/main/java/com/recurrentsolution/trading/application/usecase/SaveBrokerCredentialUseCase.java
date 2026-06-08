package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.SaveCredentialRequest;
import com.recurrentsolution.trading.application.port.AuditEventRepository;
import com.recurrentsolution.trading.application.port.BrokerCredentialRepository;
import com.recurrentsolution.trading.domain.audit.AuditEvent;
import com.recurrentsolution.trading.domain.common.BrokerType;
import com.recurrentsolution.trading.domain.credential.BrokerCredential;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * SaveBrokerCredentialUseCase — persist a user's Zerodha API key and secret.
 *
 * <p>Deactivates any existing active credential for the user before saving the new one,
 * enforcing the partial unique index on {@code broker_credential}.</p>
 */
@Service
public class SaveBrokerCredentialUseCase {

    private final BrokerCredentialRepository credentialRepository;
    private final AuditEventRepository auditEventRepository;

    public SaveBrokerCredentialUseCase(
            BrokerCredentialRepository credentialRepository,
            AuditEventRepository auditEventRepository) {
        this.credentialRepository = Objects.requireNonNull(credentialRepository);
        this.auditEventRepository = Objects.requireNonNull(auditEventRepository);
    }

    @Transactional
    public void execute(String userId, SaveCredentialRequest request) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        credentialRepository.deactivateAllByUserId(userId);

        BrokerCredential credential = BrokerCredential.create(
            userId,
            BrokerType.ZERODHA,
            request.apiKey().trim(),
            request.apiSecret().trim()
        );

        credentialRepository.save(credential);

        auditEventRepository.save(AuditEvent.webSocketEvent(
            "Broker credentials saved for user: " + userId,
            "{\"userId\":\"" + userId + "\",\"brokerType\":\"ZERODHA\"}"
        ));
    }
}
