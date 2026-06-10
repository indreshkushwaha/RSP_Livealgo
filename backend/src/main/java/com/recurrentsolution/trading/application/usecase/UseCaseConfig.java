package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.service.OrderUpdateHandler;
import com.recurrentsolution.trading.application.service.ReconciliationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;

/**
 * UseCaseConfig — wires self-references for services that require @Transactional
 * to be intercepted on internal method calls.
 */
@Configuration
public class UseCaseConfig {

    @Autowired
    public void configureSelfReferences(
            HandleZerodhaCallbackUseCase handleZerodhaCallbackUseCase,
            ReconciliationService reconciliationService,
            OrderUpdateHandler orderUpdateHandler) {
        handleZerodhaCallbackUseCase.setSelf(handleZerodhaCallbackUseCase);
        reconciliationService.setSelf(reconciliationService);
        orderUpdateHandler.setSelf(orderUpdateHandler);
    }
}
