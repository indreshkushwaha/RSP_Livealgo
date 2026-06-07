# ADR-004: PostgreSQL + Flyway (No H2, No In-Memory DB)

**Status:** Accepted  
**Date:** 2026-06-07

---

## Context

Many Spring Boot projects use H2 for tests. This creates subtle bugs:

1. H2 SQL dialect differs from PostgreSQL (different index syntax, JSONB not supported)
2. Sequence behaviour differs
3. Constraint enforcement timing differs
4. PostgreSQL advisory locks (used in reconciliation) not available in H2

## Decision

- Production: PostgreSQL in Docker
- Tests: PostgreSQL via **Testcontainers**
- H2: **Forbidden** in this project

### Flyway Migration Naming Convention

```
V{version}__{description}.sql

V1__create_run_table.sql
V2__create_leg_table.sql
V3__create_broker_order_table.sql
```

### Test Base Class Pattern

All integration tests extend `AbstractIntegrationTest`:

```java
@Testcontainers
public abstract class AbstractIntegrationTest {
    @Container
    static PostgreSQLContainer<?> postgres = 
        new PostgreSQLContainer<>("postgres:15-alpine");

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", postgres::getJdbcUrl);
        r.add("spring.datasource.username", postgres::getUsername);
        r.add("spring.datasource.password", postgres::getPassword);
    }
}
```

## Consequences

- ✅ Tests catch real SQL bugs
- ✅ PostgreSQL-specific features available in tests
- ✅ Flyway migrations validated by CI exactly as in production
- ⚠️ First test run slower (Docker image pull) — cached by CI/local Docker
