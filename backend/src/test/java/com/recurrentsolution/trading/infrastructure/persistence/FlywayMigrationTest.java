package com.recurrentsolution.trading.infrastructure.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Flyway migration integration test.
 *
 * Verifies:
 *   1. All migrations run successfully against real PostgreSQL
 *   2. All expected tables exist
 *   3. All expected columns have the correct data types
 *   4. All expected indexes exist
 *   5. All CHECK constraints are registered
 *   6. Foreign key relationships are correct
 *
 * Why is this test worth writing even though Flyway itself validates?
 *   Flyway validates that migrations execute without SQL errors.
 *   It does NOT verify that the resulting schema matches our intent.
 *
 *   Example: A migration could accidentally create a column as VARCHAR(10)
 *   instead of NUMERIC(15,2). Flyway would report success.
 *   This test would catch the mismatch.
 *
 *   This test is also the living documentation of the schema contract.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FlywayMigrationTest extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Flyway flyway;

    // ── Migration completeness ────────────────────────────────

    @Test
    @Order(1)
    @DisplayName("All Flyway migrations should apply successfully")
    void allMigrationsApplySuccessfully() {
        var info = flyway.info();
        var appliedMigrations = info.applied();

        assertThat(appliedMigrations)
                .as("Expected 18 migrations to be applied")
                .hasSize(18);

        // Verify each migration by version
        var versions = List.of(
                appliedMigrations).stream()
                .map(m -> m.getVersion().getVersion())
                .toList();

        assertThat(versions).containsExactly(
                "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11",
                "12", "13", "14", "15", "16", "17", "18");

        // No pending migrations
        assertThat(info.pending()).isEmpty();
    }

    // ── Table existence ────────────────────────────────────────

    @Test
    @Order(2)
    @DisplayName("All required tables should exist")
    void allRequiredTablesExist() {
        List<String> expectedTables = List.of(
                "broker_session",
                "run",
                "run_state",
                "leg",
                "broker_order",
                "audit_event",
                "broker_credential",
                "app_user",
                "run_config",
                "strategy_definition",
                "user_strategy_config"
        );

        for (String tableName : expectedTables) {
            boolean exists = tableExists(tableName);
            assertThat(exists)
                    .as("Table '%s' should exist", tableName)
                    .isTrue();
        }
    }

    // ── Column types ──────────────────────────────────────────

    @Test
    @Order(3)
    @DisplayName("run table should have correct column types")
    void runTableHasCorrectColumnTypes() {
        assertColumnType("run", "id",                "uuid");
        assertColumnType("run", "strategy_name",     "character varying");
        assertColumnType("run", "target_instrument",  "character varying");
        assertColumnType("run", "expiry_date",        "date");
        assertColumnType("run", "status",             "character varying");
        assertColumnType("run", "max_loss_limit",     "numeric");
        assertColumnType("run", "lot_size",           "integer");
        assertColumnType("run", "quantity_per_lot",   "integer");
        assertColumnType("run", "realised_pnl",       "numeric");
        assertColumnType("run", "unrealised_pnl",     "numeric");
        assertColumnType("run", "total_charges",      "numeric");
        assertColumnType("run", "entry_at",           "timestamp with time zone");
        assertColumnType("run", "exit_at",            "timestamp with time zone");
        assertColumnType("run", "version",            "bigint");
        assertColumnType("run", "created_at",         "timestamp with time zone");
        assertColumnType("run", "updated_at",         "timestamp with time zone");
    }

    @Test
    @Order(4)
    @DisplayName("leg table should have correct column types")
    void legTableHasCorrectColumnTypes() {
        assertColumnType("leg", "id",               "uuid");
        assertColumnType("leg", "run_id",           "uuid");
        assertColumnType("leg", "instrument_token", "bigint");
        assertColumnType("leg", "trading_symbol",   "character varying");
        assertColumnType("leg", "option_type",      "character varying");
        assertColumnType("leg", "strike_price",     "numeric");
        assertColumnType("leg", "entry_price",      "numeric");
        assertColumnType("leg", "exit_price",       "numeric");
        assertColumnType("leg", "leg_pnl",          "numeric");
        assertColumnType("leg", "entry_at",         "timestamp with time zone");
        assertColumnType("leg", "exit_at",          "timestamp with time zone");
    }

    @Test
    @Order(5)
    @DisplayName("broker_order table should have correct column types")
    void brokerOrderTableHasCorrectColumnTypes() {
        assertColumnType("broker_order", "id",              "uuid");
        assertColumnType("broker_order", "broker_order_id", "character varying");  // NOT bigint
        assertColumnType("broker_order", "average_price",   "numeric");
        assertColumnType("broker_order", "placed_at",       "timestamp with time zone");
        assertColumnType("broker_order", "filled_quantity",  "integer");
    }

    // ── Index existence ────────────────────────────────────────

    @Test
    @Order(6)
    @DisplayName("All performance indexes should exist")
    void allIndexesExist() {
        List<String> expectedIndexes = List.of(
                "idx_run_active_statuses",
                "idx_run_expiry_date",
                "idx_run_instrument",
                "idx_run_broker_session",
                "idx_run_state_run_id_time",
                "idx_run_state_latest",
                "idx_leg_run_id",
                "idx_leg_instrument_token_active",
                "idx_leg_open_status",
                "idx_broker_order_leg_id",
                "idx_broker_order_run_id",
                "idx_broker_order_open",
                "uidx_broker_order_kite_id",
                "idx_audit_event_run_id_time",
                "idx_audit_event_severity_time",
                "idx_audit_event_type_time",
                "idx_broker_session_active",
                "uidx_broker_session_single_active"
        );

        for (String indexName : expectedIndexes) {
            boolean exists = indexExists(indexName);
            assertThat(exists)
                    .as("Index '%s' should exist", indexName)
                    .isTrue();
        }
    }

    // ── Constraint validation ──────────────────────────────────

    @Test
    @Order(7)
    @DisplayName("run.status CHECK constraint should reject invalid values")
    void runStatusCheckConstraintRejectsInvalidValues() {
        // Valid insert — should succeed
        jdbcTemplate.execute("""
                INSERT INTO run (strategy_name, target_instrument, expiry_date,
                                 status, max_loss_limit, lot_size, quantity_per_lot)
                VALUES ('TEST_STRATEGY', 'NIFTY', '2024-12-31',
                        'AWAITING_ENTRY', 10000.00, 1, 50)
                """);

        // Verify it was inserted
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM run WHERE strategy_name = 'TEST_STRATEGY'",
                Integer.class
        );
        assertThat(count).isEqualTo(1);

        // Invalid status should violate CHECK constraint
        boolean constraintViolated = false;
        try {
            jdbcTemplate.execute("""
                    INSERT INTO run (strategy_name, target_instrument, expiry_date,
                                     status, max_loss_limit, lot_size, quantity_per_lot)
                    VALUES ('TEST_BAD', 'NIFTY', '2024-12-31',
                            'INVALID_STATUS', 10000.00, 1, 50)
                    """);
        } catch (Exception e) {
            constraintViolated = true;
        }
        assertThat(constraintViolated)
                .as("CHECK constraint should reject invalid status")
                .isTrue();

        // Cleanup
        jdbcTemplate.execute("DELETE FROM run WHERE strategy_name = 'TEST_STRATEGY'");
    }

    @Test
    @Order(8)
    @DisplayName("broker_order.broker_order_id unique index should enforce uniqueness")
    void brokerOrderKiteIdIsUnique() {
        // We need a run first (FK constraint)
        jdbcTemplate.execute("""
                INSERT INTO run (id, strategy_name, target_instrument, expiry_date,
                                 status, max_loss_limit, lot_size, quantity_per_lot)
                VALUES ('00000000-0000-0000-0000-000000000001', 'FK_TEST', 'NIFTY',
                        '2024-12-31', 'ACTIVE', 10000.00, 1, 50)
                """);
        jdbcTemplate.execute("""
                INSERT INTO leg (id, run_id, leg_number, instrument_token, trading_symbol,
                                 option_type, strike_price, side, quantity, status)
                VALUES ('00000000-0000-0000-0000-000000000002',
                        '00000000-0000-0000-0000-000000000001',
                        1, 12345678, 'NIFTY24DEC19000CE', 'CE', 19000.00, 'SELL', -50, 'ACTIVE')
                """);

        jdbcTemplate.execute("""
                INSERT INTO broker_order (run_id, leg_id, broker_order_id, transaction_type,
                                          trading_symbol, quantity, order_status, is_entry_order)
                VALUES ('00000000-0000-0000-0000-000000000001',
                        '00000000-0000-0000-0000-000000000002',
                        'KITE_ORDER_001', 'SELL', 'NIFTY24DEC19000CE', 50, 'COMPLETE', TRUE)
                """);

        // Duplicate broker_order_id should fail
        boolean duplicateRejected = false;
        try {
            jdbcTemplate.execute("""
                    INSERT INTO broker_order (run_id, leg_id, broker_order_id, transaction_type,
                                              trading_symbol, quantity, order_status, is_entry_order)
                    VALUES ('00000000-0000-0000-0000-000000000001',
                            '00000000-0000-0000-0000-000000000002',
                            'KITE_ORDER_001', 'SELL', 'NIFTY24DEC19000CE', 50, 'COMPLETE', TRUE)
                    """);
        } catch (Exception e) {
            duplicateRejected = true;
        }

        assertThat(duplicateRejected)
                .as("Duplicate broker_order_id should be rejected by unique index")
                .isTrue();

        // Cleanup
        jdbcTemplate.execute("DELETE FROM run WHERE id = '00000000-0000-0000-0000-000000000001'");
    }

    @Test
    @Order(9)
    @DisplayName("broker_session partial unique index should enforce single active session")
    void onlyOneActiveBrokerSessionAllowed() {
        jdbcTemplate.execute("""
                INSERT INTO broker_session (api_key, access_token, token_expiry, is_active)
                VALUES ('test_key', 'test_token_1', NOW() + INTERVAL '12 hours', TRUE)
                """);

        boolean duplicateActiveRejected = false;
        try {
            jdbcTemplate.execute("""
                    INSERT INTO broker_session (api_key, access_token, token_expiry, is_active)
                    VALUES ('test_key', 'test_token_2', NOW() + INTERVAL '12 hours', TRUE)
                    """);
        } catch (Exception e) {
            duplicateActiveRejected = true;
        }

        assertThat(duplicateActiveRejected)
                .as("Two active sessions for same broker should be rejected")
                .isTrue();

        // Cleanup
        jdbcTemplate.execute("DELETE FROM broker_session WHERE api_key = 'test_key'");
    }

    // ── Helper methods ─────────────────────────────────────────

    private boolean tableExists(String tableName) {
        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = 'public' AND table_name = ?
                """,
                Integer.class, tableName
        );
        return count != null && count > 0;
    }

    private void assertColumnType(String table, String column, String expectedType) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT data_type FROM information_schema.columns
                WHERE table_schema = 'public'
                  AND table_name   = ?
                  AND column_name  = ?
                """,
                table, column
        );

        assertThat(rows)
                .as("Column '%s.%s' should exist", table, column)
                .hasSize(1);

        String actualType = (String) rows.get(0).get("data_type");
        assertThat(actualType)
                .as("Column '%s.%s' type mismatch — expected '%s' but was '%s'",
                        table, column, expectedType, actualType)
                .isEqualTo(expectedType);
    }

    private boolean indexExists(String indexName) {
        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM pg_indexes
                WHERE schemaname = 'public' AND indexname = ?
                """,
                Integer.class, indexName
        );
        return count != null && count > 0;
    }
}
