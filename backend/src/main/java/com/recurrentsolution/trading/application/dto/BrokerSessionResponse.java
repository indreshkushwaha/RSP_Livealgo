package com.recurrentsolution.trading.application.dto;

import com.recurrentsolution.trading.domain.common.BrokerName;
import com.recurrentsolution.trading.domain.session.BrokerSession;

import java.time.Instant;
import java.util.UUID;

/** Response returned after a successful broker login. */
public record BrokerSessionResponse(
        UUID       id,
        BrokerName brokerName,
        String     brokerUserId,
        String     brokerUsername,
        boolean    isActive,
        Instant    tokenExpiry,
        Instant    createdAt
) {
    public static BrokerSessionResponse from(BrokerSession s) {
        return new BrokerSessionResponse(
            s.id(), s.brokerName(), s.brokerUserId(), s.brokerUsername(),
            s.isActive(), s.tokenExpiry(), s.createdAt()
        );
    }
}
