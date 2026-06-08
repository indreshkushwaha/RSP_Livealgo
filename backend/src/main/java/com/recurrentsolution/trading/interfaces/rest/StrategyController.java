package com.recurrentsolution.trading.interfaces.rest;

import com.recurrentsolution.trading.application.dto.PhaseSpreadConfigRequest;
import com.recurrentsolution.trading.application.dto.PhaseSpreadConfigResponse;
import com.recurrentsolution.trading.application.usecase.GetStrategyConfigUseCase;
import com.recurrentsolution.trading.application.usecase.UpdateStrategyConfigUseCase;
import com.recurrentsolution.trading.domain.strategy.config.StrategyType;
import com.recurrentsolution.trading.infrastructure.security.AuthenticatedUserPrincipal;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * REST interface for per-user strategy configuration.
 *
 * <p>Full URL example: {@code GET http://localhost:8080/api/v1/strategies/PHASE_SPREAD/config}</p>
 */
@RestController
@RequestMapping("/v1/strategies")
public class StrategyController {

    private final GetStrategyConfigUseCase getStrategyConfigUseCase;
    private final UpdateStrategyConfigUseCase updateStrategyConfigUseCase;

    public StrategyController(
            GetStrategyConfigUseCase getStrategyConfigUseCase,
            UpdateStrategyConfigUseCase updateStrategyConfigUseCase) {
        this.getStrategyConfigUseCase = getStrategyConfigUseCase;
        this.updateStrategyConfigUseCase = updateStrategyConfigUseCase;
    }

    @GetMapping("/{strategyType}/config")
    public PhaseSpreadConfigResponse getConfig(@PathVariable StrategyType strategyType) {
        UUID userId = UUID.fromString(AuthenticatedUserPrincipal.requireUserId());
        return PhaseSpreadConfigResponse.from(
                getStrategyConfigUseCase.getEffectiveConfig(userId, strategyType));
    }

    @PutMapping("/{strategyType}/config")
    public PhaseSpreadConfigResponse updateConfig(
            @PathVariable StrategyType strategyType,
            @Valid @RequestBody PhaseSpreadConfigRequest request) {
        UUID userId = UUID.fromString(AuthenticatedUserPrincipal.requireUserId());
        return updateStrategyConfigUseCase.updateConfig(userId, strategyType, request);
    }
}
