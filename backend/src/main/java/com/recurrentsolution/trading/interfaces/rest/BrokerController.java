package com.recurrentsolution.trading.interfaces.rest;

import com.recurrentsolution.trading.application.dto.BrokerCredentialResponse;
import com.recurrentsolution.trading.application.dto.BrokerLoginUrlResponse;
import com.recurrentsolution.trading.application.dto.BrokerSessionStatusResponse;
import com.recurrentsolution.trading.application.dto.SaveCredentialRequest;
import com.recurrentsolution.trading.application.usecase.GenerateBrokerLoginUrlUseCase;
import com.recurrentsolution.trading.application.usecase.GetBrokerCredentialUseCase;
import com.recurrentsolution.trading.application.usecase.GetBrokerSessionStatusUseCase;
import com.recurrentsolution.trading.application.usecase.HandleZerodhaCallbackUseCase;
import com.recurrentsolution.trading.application.usecase.SaveBrokerCredentialUseCase;
import com.recurrentsolution.trading.infrastructure.security.AuthenticatedUserPrincipal;
import com.recurrentsolution.trading.shared.exception.InvalidRequestException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * BrokerController — REST interface for per-user Zerodha credential and session management.
 *
 * <p>Controllers delegate exclusively to use cases — no Zerodha SDK or business logic here.</p>
 */
@RestController
@RequestMapping("/v1/broker")
public class BrokerController {

    private final SaveBrokerCredentialUseCase saveBrokerCredentialUseCase;
    private final GenerateBrokerLoginUrlUseCase generateBrokerLoginUrlUseCase;
    private final HandleZerodhaCallbackUseCase handleZerodhaCallbackUseCase;
    private final GetBrokerSessionStatusUseCase getBrokerSessionStatusUseCase;
    private final GetBrokerCredentialUseCase getBrokerCredentialUseCase;

    public BrokerController(
            SaveBrokerCredentialUseCase saveBrokerCredentialUseCase,
            GenerateBrokerLoginUrlUseCase generateBrokerLoginUrlUseCase,
            HandleZerodhaCallbackUseCase handleZerodhaCallbackUseCase,
            GetBrokerSessionStatusUseCase getBrokerSessionStatusUseCase,
            GetBrokerCredentialUseCase getBrokerCredentialUseCase) {
        this.saveBrokerCredentialUseCase = saveBrokerCredentialUseCase;
        this.generateBrokerLoginUrlUseCase = generateBrokerLoginUrlUseCase;
        this.handleZerodhaCallbackUseCase = handleZerodhaCallbackUseCase;
        this.getBrokerSessionStatusUseCase = getBrokerSessionStatusUseCase;
        this.getBrokerCredentialUseCase = getBrokerCredentialUseCase;
    }

    @PostMapping("/credentials")
    @ResponseStatus(HttpStatus.CREATED)
    public void saveCredentials(@RequestBody @Valid SaveCredentialRequest request) {
        saveBrokerCredentialUseCase.execute(AuthenticatedUserPrincipal.requireUserId(), request);
    }

    @PostMapping("/connect")
    public BrokerLoginUrlResponse connect() {
        return generateBrokerLoginUrlUseCase.execute(AuthenticatedUserPrincipal.requireUserId());
    }

    /**
     * OAuth callback from Zerodha redirect.
     *
     * <p>{@code userId} is accepted as a query param because browser redirects do not
     * send custom headers. Configure your Kite redirect URL as:
     * {@code https://your-app/api/v1/broker/callback?userId=YOUR_USER_ID}</p>
     */
    @GetMapping("/callback")
    public BrokerSessionStatusResponse callback(
            @RequestParam("request_token") String requestToken,
            @RequestParam(value = "userId", required = false) String userId,
            @RequestParam(value = "status", required = false) String status) {
        if (status != null && !status.isBlank() && !"success".equalsIgnoreCase(status)) {
            throw new InvalidRequestException("Zerodha login failed with status: " + status);
        }
        if (userId == null || userId.isBlank()) {
            throw new InvalidRequestException("userId query parameter is required");
        }
        return handleZerodhaCallbackUseCase.handleCallback(userId.trim(), requestToken.trim());
    }

    @GetMapping("/session")
    public BrokerSessionStatusResponse getSession() {
        return getBrokerSessionStatusUseCase.execute(AuthenticatedUserPrincipal.requireUserId());
    }

    /** Return saved Kite API credentials for the settings form. */
    @GetMapping("/credentials")
    public BrokerCredentialResponse getCredentials() {
        return getBrokerCredentialUseCase.execute(AuthenticatedUserPrincipal.requireUserId());
    }
}
