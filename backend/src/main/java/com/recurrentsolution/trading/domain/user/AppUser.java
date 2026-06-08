package com.recurrentsolution.trading.domain.user;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * AppUser — platform user account for signup / login.
 *
 * <p>The {@code id} is used as the multi-tenant {@code userId} across broker credentials,
 * sessions, and runs ({@code created_by}).</p>
 */
public class AppUser {

    private final UUID    id;
    private final String  email;
    private final String  passwordHash;
    private final String  displayName;
    private final Instant createdAt;
    private final Instant updatedAt;

    private AppUser(
            UUID id,
            String email,
            String passwordHash,
            String displayName,
            Instant createdAt,
            Instant updatedAt) {
        this.id           = Objects.requireNonNull(id);
        this.email        = Objects.requireNonNull(email);
        this.passwordHash = Objects.requireNonNull(passwordHash);
        this.displayName  = Objects.requireNonNull(displayName);
        this.createdAt    = Objects.requireNonNull(createdAt);
        this.updatedAt    = Objects.requireNonNull(updatedAt);
    }

    public static AppUser create(String email, String passwordHash, String displayName) {
        Instant now = Instant.now();
        return new AppUser(UUID.randomUUID(), email.toLowerCase().trim(), passwordHash, displayName.trim(), now, now);
    }

    public static AppUser reconstitute(
            UUID id,
            String email,
            String passwordHash,
            String displayName,
            Instant createdAt,
            Instant updatedAt) {
        return new AppUser(id, email, passwordHash, displayName, createdAt, updatedAt);
    }

    /** Platform user id used as tenant key (stored as string in JWT and headers). */
    public String userId() {
        return id.toString();
    }

    public UUID       id()           { return id;           }
    public String     email()        { return email;        }
    public String     passwordHash() { return passwordHash; }
    public String     displayName()  { return displayName;  }
    public Instant    createdAt()    { return createdAt;    }
    public Instant    updatedAt()    { return updatedAt;    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof AppUser that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
