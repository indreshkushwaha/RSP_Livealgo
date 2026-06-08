package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.AuthResponse;
import com.recurrentsolution.trading.application.dto.SignupRequest;
import com.recurrentsolution.trading.application.port.PasswordHasherPort;
import com.recurrentsolution.trading.application.port.TokenServicePort;
import com.recurrentsolution.trading.application.port.UserRepository;
import com.recurrentsolution.trading.domain.user.AppUser;
import com.recurrentsolution.trading.shared.exception.InvalidRequestException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
public class SignupUseCase {

    private final UserRepository userRepository;
    private final PasswordHasherPort passwordHasher;
    private final TokenServicePort tokenService;

    public SignupUseCase(
            UserRepository userRepository,
            PasswordHasherPort passwordHasher,
            TokenServicePort tokenService) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.passwordHasher = Objects.requireNonNull(passwordHasher);
        this.tokenService = Objects.requireNonNull(tokenService);
    }

    @Transactional
    public AuthResponse execute(SignupRequest request) {
        String email = request.email().toLowerCase().trim();

        if (userRepository.existsByEmail(email)) {
            throw new InvalidRequestException("An account with this email already exists");
        }

        AppUser user = AppUser.create(
            email,
            passwordHasher.hash(request.password()),
            request.displayName()
        );

        AppUser saved = userRepository.save(user);
        String token = tokenService.generateToken(saved);

        return new AuthResponse(token, saved.userId(), saved.email(), saved.displayName());
    }
}
