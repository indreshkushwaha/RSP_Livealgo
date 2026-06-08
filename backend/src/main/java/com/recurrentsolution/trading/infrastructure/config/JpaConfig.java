package com.recurrentsolution.trading.infrastructure.config;

import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * JPA and Spring Data configuration.
 *
 * <h2>@EnableJpaAuditing</h2>
 * Activates automatic population of {@code @CreatedDate} and {@code @LastModifiedDate}
 * fields in JPA entities. In Phase 9 (Persistence Layer), our entity base class will use
 * these annotations to automatically set {@code created_at} and {@code updated_at}
 * without manual code in every save operation.
 *
 * <h2>@EnableJpaRepositories</h2>
 * Explicitly scopes Spring Data repository scanning to the infrastructure.persistence
 * package only. Without this, Spring Boot scans from the root package — which is correct,
 * but explicit scoping makes the architecture boundary visible.
 */
@Configuration
@EnableJpaAuditing
@EnableJpaRepositories(
        basePackages = "com.recurrentsolution.trading.infrastructure.persistence"
)
@EntityScan(
        basePackages = "com.recurrentsolution.trading.infrastructure.persistence"
)
public class JpaConfig {
    // No beans needed here — the annotations do the work.
    // Auditing bean customisation (e.g. custom AuditorAware) will be added in Phase 22 (Auth).
}
