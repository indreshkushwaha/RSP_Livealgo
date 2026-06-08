package com.recurrentsolution.trading.infrastructure.persistence.user;

import com.recurrentsolution.trading.application.port.UserRepository;
import com.recurrentsolution.trading.domain.user.AppUser;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Repository
public class AppUserPersistenceAdapter implements UserRepository {

    private final AppUserJpaRepository userRepo;

    public AppUserPersistenceAdapter(AppUserJpaRepository userRepo) {
        this.userRepo = userRepo;
    }

    @Override @Transactional
    public AppUser save(AppUser user) {
        return toDomain(userRepo.save(toEntity(user)));
    }

    @Override @Transactional(readOnly = true)
    public Optional<AppUser> findByEmail(String email) {
        return userRepo.findByEmailIgnoreCase(email).map(this::toDomain);
    }

    @Override @Transactional(readOnly = true)
    public Optional<AppUser> findById(String userId) {
        return userRepo.findById(UUID.fromString(userId)).map(this::toDomain);
    }

    @Override @Transactional(readOnly = true)
    public boolean existsByEmail(String email) {
        return userRepo.existsByEmailIgnoreCase(email);
    }

    private AppUserJpaEntity toEntity(AppUser u) {
        AppUserJpaEntity e = new AppUserJpaEntity();
        e.setId(u.id());
        e.setEmail(u.email());
        e.setPasswordHash(u.passwordHash());
        e.setDisplayName(u.displayName());
        e.setCreatedAt(u.createdAt());
        e.setUpdatedAt(u.updatedAt());
        return e;
    }

    private AppUser toDomain(AppUserJpaEntity e) {
        return AppUser.reconstitute(
            e.getId(),
            e.getEmail(),
            e.getPasswordHash(),
            e.getDisplayName(),
            e.getCreatedAt(),
            e.getUpdatedAt()
        );
    }
}
