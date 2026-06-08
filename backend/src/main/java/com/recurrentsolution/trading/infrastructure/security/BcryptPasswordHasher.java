package com.recurrentsolution.trading.infrastructure.security;

import com.recurrentsolution.trading.application.port.PasswordHasherPort;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * BCrypt password hashing — uses Spring Security's encoder behind the application port.
 */
@Component
public class BcryptPasswordHasher implements PasswordHasherPort {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder();

    @Override
    public String hash(String plainPassword) {
        return encoder.encode(plainPassword);
    }

    @Override
    public boolean matches(String plainPassword, String passwordHash) {
        return encoder.matches(plainPassword, passwordHash);
    }
}
