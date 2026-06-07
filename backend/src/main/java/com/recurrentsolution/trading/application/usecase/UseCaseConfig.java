package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.service.ReconciliationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;

/**
 * UseCaseConfig — wires self-references for services that require @Transactional
 * to be intercepted on internal method calls.
 *
 * <p>Spring's AOP proxy does not intercept self-calls via {@code this}. Injecting
 * the Spring-managed proxy into the bean itself (via {@code @Autowired setSelf()})
 * ensures the {@code @Transactional} boundary is honoured when a public method calls
 * another public method on the same bean.</p>
 *
 * <h2>Beans wired here</h2>
 * <ul>
 *   <li>{@link BrokerLoginUseCase} — {@code persistSession()} is {@code @Transactional},
 *       called from {@code login()} which is not.</li>
 *   <li>{@link ReconciliationService} — {@code applyUpdate()} is {@code @Transactional},
 *       called from {@code reconcile()} which is not (broker calls must be outside TX).</li>
 * </ul>
 */
@Configuration
public class UseCaseConfig {

    @Autowired
    public void configureSelfReferences(
            BrokerLoginUseCase brokerLoginUseCase,
            ReconciliationService reconciliationService) {
        brokerLoginUseCase.setSelf(brokerLoginUseCase);
        reconciliationService.setSelf(reconciliationService);
    }
}
