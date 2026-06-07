package com.recurrentsolution.trading.application.usecase;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;

/**
 * UseCaseConfig — wires self-references for use cases that require them.
 *
 * <p>{@link BrokerLoginUseCase} calls a {@code @Transactional} method on itself.
 * Spring's AOP proxy does not intercept self-calls via {@code this}. Injecting
 * the Spring-managed proxy into the bean itself (via {@code @Autowired setSelf()})
 * ensures the transaction boundary is applied correctly.</p>
 */
@Configuration
public class UseCaseConfig {

    @Autowired
    public void configureSelfReferences(BrokerLoginUseCase brokerLoginUseCase) {
        brokerLoginUseCase.setSelf(brokerLoginUseCase);
    }
}
