package com.recurrentsolution.trading.application.port;

import com.recurrentsolution.trading.domain.user.AppUser;

import java.util.Optional;

/**
 * UserRepository — port for platform user persistence.
 */
public interface UserRepository {

    AppUser save(AppUser user);

    Optional<AppUser> findByEmail(String email);

    Optional<AppUser> findById(String userId);

    boolean existsByEmail(String email);
}
