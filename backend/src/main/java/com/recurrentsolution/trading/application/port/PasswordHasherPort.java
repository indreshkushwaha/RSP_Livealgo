package com.recurrentsolution.trading.application.port;

/**
 * PasswordHasherPort — hash and verify passwords without exposing algorithm details to use cases.
 */
public interface PasswordHasherPort {

    String hash(String plainPassword);

    boolean matches(String plainPassword, String passwordHash);
}
