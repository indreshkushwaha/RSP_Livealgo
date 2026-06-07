package com.recurrentsolution.trading.infrastructure.persistence;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Base class for all integration tests that require a real PostgreSQL database.
 *
 * Why @Testcontainers + @Container static field?
 *   The @Container annotation on a static field means the container is shared
 *   across ALL test methods in the class hierarchy. Spring's context is also
 *   reused because the datasource URL is the same for all tests in the suite.
 *   This means the expensive Postgres startup happens ONCE per test suite run,
 *   not once per test class.
 *
 * Why NOT H2?
 *   - H2 has different SQL dialect (missing PostgreSQL-specific types, functions)
 *   - gen_random_uuid(), TIMESTAMPTZ, partial indexes — all require real Postgres
 *   - Flyway migrations using Postgres syntax would fail under H2
 *   - ADR-004 mandates: no H2, ever.
 *
 * Why postgres:15-alpine?
 *   - Matches docker-compose.yml and docker-compose.ci.yml exactly.
 *   - Alpine = smaller image = faster CI pull.
 *   - Version 15 explicitly avoids Testcontainers pulling 'latest'
 *     which could introduce unexpected behaviour between runs.
 */
@Testcontainers
public abstract class AbstractIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:15-alpine")
                    .withDatabaseName("trading_test_db")
                    .withUsername("test_user")
                    .withPassword("test_pass")
                    // Disable fsync for speed — tests don't need crash recovery
                    .withCommand("postgres", "-c", "fsync=off",
                                             "-c", "synchronous_commit=off",
                                             "-c", "max_connections=50");

    /**
     * Registers the Testcontainers datasource URL into Spring's property sources
     * BEFORE the application context is created. This is the official Testcontainers
     * pattern for Spring Boot integration tests.
     */
    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",      postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        // Flyway also needs explicit credentials (it has its own connection)
        registry.add("spring.flyway.url",          postgres::getJdbcUrl);
        registry.add("spring.flyway.user",         postgres::getUsername);
        registry.add("spring.flyway.password",     postgres::getPassword);
    }
}
