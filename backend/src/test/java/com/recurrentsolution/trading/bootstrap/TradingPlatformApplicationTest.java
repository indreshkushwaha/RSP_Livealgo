package com.recurrentsolution.trading.bootstrap;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Smoke test: verifies the Spring context loads successfully with a real PostgreSQL container.
 *
 * Why Testcontainers instead of H2?
 *   - H2 has dialect differences that hide real SQL bugs.
 *   - PostgreSQL-specific features (JSONB, sequences, advisory locks) would break under H2.
 *   - This test guarantees the application ACTUALLY starts against a real database engine.
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class TradingPlatformApplicationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine")
            .withDatabaseName("trading_test_db")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Test
    void contextLoads() {
        // If the context fails to start, this test fails with a detailed error.
        // No assertions needed — the act of loading IS the assertion.
    }
}
