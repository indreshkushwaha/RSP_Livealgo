# Live Algo Trading Platform

Production-grade options trading platform for Nifty ATM Short Straddle strategies.

## Technology Stack

| Layer | Technology |
|-------|-----------|
| Backend | Java 21, Spring Boot 3, Maven |
| Database | PostgreSQL 15, Flyway |
| Frontend | React 18, TypeScript, Vite, Tailwind CSS |
| State | Zustand, React Query |
| Broker | Zerodha Kite Connect |
| Infrastructure | Docker Compose |
| Tests | JUnit 5, Testcontainers, Vitest |

## Architecture

See [docs/APPLICATION_ARCHITECTURE.md](docs/APPLICATION_ARCHITECTURE.md) for end-to-end flows, runtime behaviour, and frontend integration.

Hexagonal Architecture (Ports & Adapters):

```
backend/src/main/java/com/recurrentsolution/trading/
├── bootstrap/          ← Spring wiring, main class
├── domain/             ← Pure business logic (no Spring, no JPA)
│   ├── run/            ← Run aggregate (the core entity)
│   ├── leg/            ← Trade legs
│   ├── order/          ← Broker orders
│   ├── strategy/       ← Strategy definitions
│   └── common/         ← Shared domain types
├── application/        ← Use cases, port interfaces
├── runtime/            ← Live actors (RunOrchestrator, registries)
├── infrastructure/     ← DB adapters, broker client, schedulers
├── interfaces/         ← REST controllers, WebSocket handlers
└── shared/             ← Utilities
```

## Prerequisites

- Docker Desktop (or Docker Engine + Docker Compose)
- Java 21 (for running backend locally)
- Node.js 20+ (for running frontend locally)
- Maven 3.9+

## Quick Start — Local Development

### 1. Start PostgreSQL

```bash
docker compose up -d
```

This starts PostgreSQL on `localhost:5432`.

Verify:
```bash
docker compose ps
# trading_postgres should show "healthy"
```

### 2. Start Backend

```bash
cd backend
./mvnw spring-boot:run
```

Backend starts at `http://localhost:8080`

- Swagger UI: http://localhost:8080/api/swagger-ui.html
- Actuator: http://localhost:8080/api/actuator/health

### 3. Start Frontend

```bash
cd frontend
npm install
npm run dev
```

Frontend starts at `http://localhost:5173`

### 4. Optional: pgAdmin

```bash
docker compose --profile tools up -d
```

pgAdmin at: http://localhost:5050  
Login: `admin@trading.local` / `admin`

## Environment Configuration

Copy `.env.example` to `.env.local` and fill in secrets:

```bash
cp .env.example .env.local
# Edit .env.local with your Kite API credentials
```

**Never commit `.env.local` to git.**

## Running Tests

### Backend

```bash
cd backend

# Unit tests only (fast, no Docker needed)
./mvnw test

# Integration tests (requires Docker for Testcontainers)
./mvnw verify

# Specific test class
./mvnw test -Dtest=TradingPlatformApplicationTest
```

### Frontend

```bash
cd frontend

# Unit tests
npm test

# With UI
npm run test:ui

# Coverage
npm run test:coverage

# Type check
npm run type-check

# Lint
npm run lint
```

## Implementation Phases

| Phase | Description | Status |
|-------|-------------|--------|
| 1 | Project Bootstrap | ✅ Complete |
| 2 | Docker Infrastructure | ⏳ Next |
| 3 | PostgreSQL + Flyway | ⏳ Pending |
| 4 | Backend Maven Skeleton | ⏳ Pending |
| 5 | Frontend React Skeleton | ⏳ Pending |
| 6 | Hexagonal Structure | ⏳ Pending |
| 7 | Domain Model | ⏳ Pending |
| ... | ... | ... |

## Architecture Decision Records

All architectural decisions are documented in `docs/adr/`:

- [ADR-001: Hexagonal Architecture](docs/adr/ADR-001-hexagonal-architecture.md)
- [ADR-002: Single Writer Principle](docs/adr/ADR-002-single-writer-run-orchestrator.md)
- [ADR-003: No Broker Calls in Transactions](docs/adr/ADR-003-no-broker-calls-in-transactions.md)
- [ADR-004: PostgreSQL + Flyway](docs/adr/ADR-004-postgresql-flyway-no-h2.md)

## Key Architectural Rules

1. **Domain is framework-free**: No Spring, JPA, or broker SDKs in `domain/`
2. **Single Writer**: Only `RunOrchestrator` may mutate a Run's state
3. **No broker calls in transactions**: Broker → success → then persist
4. **Real DB in tests**: Testcontainers, never H2
5. **Broker is truth**: Memory < Database < Broker in reconciliation
6. **No tick storage**: Only latest quote per instrument (QuoteCache)
7. **Snapshot broadcasting**: WebSocket pushes at 500ms intervals, not per-tick

## License

Private — All rights reserved.
