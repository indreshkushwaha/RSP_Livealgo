package com.recurrentsolution.trading.bootstrap;

import com.recurrentsolution.trading.infrastructure.persistence.AbstractIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Application context smoke test.
 *
 * Verifies the Spring application context starts successfully
 * with a real PostgreSQL database and all Flyway migrations applied.
 *
 * Extends AbstractIntegrationTest to reuse the shared Testcontainer —
 * this means the same Postgres container is used for both the context
 * load test and the FlywayMigrationTest, avoiding double container startup.
 */
@SpringBootTest
@ActiveProfiles("test")
class TradingPlatformApplicationTest extends AbstractIntegrationTest {

    @Test
    @DisplayName("Spring application context should load with Flyway migrations applied")
    void contextLoads() {
        // Context loading IS the assertion.
        // If Flyway fails, Spring context fails, this test fails.
    }
}
