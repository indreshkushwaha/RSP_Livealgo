package com.recurrentsolution.trading.interfaces.rest;

import com.recurrentsolution.trading.application.dto.AuthResponse;
import com.recurrentsolution.trading.application.dto.LoginRequest;
import com.recurrentsolution.trading.application.dto.SignupRequest;
import com.recurrentsolution.trading.application.usecase.LoginUseCase;
import com.recurrentsolution.trading.application.usecase.SignupUseCase;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * AuthController — platform user signup and login.
 */
@RestController
@RequestMapping("/v1/auth")
public class AuthController {

    private final SignupUseCase signupUseCase;
    private final LoginUseCase loginUseCase;

    public AuthController(SignupUseCase signupUseCase, LoginUseCase loginUseCase) {
        this.signupUseCase = signupUseCase;
        this.loginUseCase = loginUseCase;
    }

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse signup(@RequestBody @Valid SignupRequest request) {
        return signupUseCase.execute(request);
    }

    @PostMapping("/login")
    public AuthResponse login(@RequestBody @Valid LoginRequest request) {
        return loginUseCase.execute(request);
    }
}
