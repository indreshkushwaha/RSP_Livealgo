package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.AuthResponse;
import com.recurrentsolution.trading.application.dto.LoginRequest;
import com.recurrentsolution.trading.application.port.PasswordHasherPort;
import com.recurrentsolution.trading.application.port.TokenServicePort;
import com.recurrentsolution.trading.application.port.UserRepository;
import com.recurrentsolution.trading.domain.user.AppUser;
import com.recurrentsolution.trading.shared.exception.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
public class LoginUseCase {

    private final UserRepository userRepository;
    private final PasswordHasherPort passwordHasher;
    private final TokenServicePort tokenService;

    public LoginUseCase(
            UserRepository userRepository,
            PasswordHasherPort passwordHasher,
            TokenServicePort tokenService) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.passwordHasher = Objects.requireNonNull(passwordHasher);
        this.tokenService = Objects.requireNonNull(tokenService);
    }

    @Transactional(readOnly = true)
    public AuthResponse execute(LoginRequest request) {
        AppUser user = userRepository.findByEmail(request.email().toLowerCase().trim())
            .orElseThrow(() -> new AuthenticationException("Invalid email or password"));

        if (!passwordHasher.matches(request.password(), user.passwordHash())) {
            throw new AuthenticationException("Invalid email or password");
        }

        String token = tokenService.generateToken(user);
        return new AuthResponse(token, user.userId(), user.email(), user.displayName());
    }
}
