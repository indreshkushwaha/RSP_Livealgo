# Application Architecture

Developer reference for the Live Algo Trading Platform: end-to-end flows, runtime behaviour, persistence, and frontend integration. For architectural **decisions**, see the ADRs in [docs/adr/](adr/). This document describes **how the system works today** (post race-condition remediation).

---

## Table of contents

1. [Overview and scope](#1-overview-and-scope)
2. [Layered architecture](#2-layered-architecture)
3. [Core domain model](#3-core-domain-model)
4. [Concurrency and single-writer model](#4-concurrency-and-single-writer-model)
5. [Application startup sequence](#5-application-startup-sequence)
6. [Run lifecycle flows](#6-run-lifecycle-flows)
7. [Order placement and update pipeline](#7-order-placement-and-update-pipeline)
8. [Reconciliation and recovery engine](#8-reconciliation-and-recovery-engine)
9. [Persistence and caching](#9-persistence-and-caching)
10. [REST API and use-case map](#10-rest-api-and-use-case-map)
11. [Frontend architecture and data sync](#11-frontend-architecture-and-data-sync)
12. [Event catalog, configuration, and operational notes](#12-event-catalog-configuration-and-operational-notes)

---

## 1. Overview and scope

### Purpose

The platform executes live options algorithmic strategies against Zerodha Kite Connect. Two strategy families are supported:

| Strategy | Name constant | Entry mode |
|----------|---------------|------------|
| Phase Spread | `PHASE_SPREAD` | Scheduled ENTRY/EXIT tasks; 4-leg CE/PE spreads with pair rolls |
| Short Straddle (legacy) | `ShortStraddle` | Tick-driven entry when `AWAITING_ENTRY` |

All live run state mutations flow through a single runtime actor: **`RunOrchestrator`**. REST controllers and use cases record intent and persist aggregates; the orchestrator owns in-memory state and broker interactions.

### Technology stack

| Layer | Technology |
|-------|------------|
| Backend | Java 21, Spring Boot 3, Maven |
| Database | PostgreSQL 15, Flyway |
| Frontend | React 18, TypeScript, Vite, Tailwind CSS |
| Client state | Zustand (WebSocket), React Query (REST) |
| Broker | Zerodha Kite Connect (REST + WebSocket) |
| Real-time | STOMP over SockJS |
| Infrastructure | Docker Compose |

Entry point: [`TradingPlatformApplication.java`](../backend/src/main/java/com/recurrentsolution/trading/bootstrap/TradingPlatformApplication.java)

### High-level system diagram

```mermaid
flowchart LR
  subgraph client [Frontend]
    UI[React Pages]
    RQ[React Query]
    WSClient[STOMP wsStore]
  end
  subgraph server [Backend]
    REST[RunController etc]
    UC[Use Cases]
    RO[RunOrchestrator]
    Cache[RunCache]
    Kite[KiteWebSocketAdapter]
  end
  DB[(PostgreSQL)]
  Broker[Zerodha Kite]

  UI --> RQ --> REST --> UC
  UC --> DB
  UC -->|Spring events| RO
  RO --> Cache
  RO --> DB
  Kite --> Broker
  Kite -->|ticks and orders| RO
  Cache --> WSClient
  WSClient --> UI
```

**Data paths:**

- **Commands** (create run, square-off): Browser → REST → use case → DB + event → orchestrator
- **Market data**: Kite WS → `QuoteCache` → tick evaluation + dashboard snapshots
- **Live dashboard**: `RunCache` → `DashboardSnapshotBuilder` → STOMP `/topic/dashboard` → frontend `wsStore`

---

## 2. Layered architecture

The backend follows **hexagonal architecture** ([ADR-001](adr/ADR-001-hexagonal-architecture.md)).

### Package map

```
backend/src/main/java/com/recurrentsolution/trading/
├── bootstrap/          Spring wiring, application entry, session bootstrap
├── domain/             Pure business logic (no Spring, no JPA)
│   ├── run/            Run aggregate, RunStatus, RunState
│   ├── leg/            Leg, LegStatus
│   ├── order/          BrokerOrder, BrokerOrderStatus
│   ├── pair/           OptionPair (phase spread)
│   ├── reconciliation/ Snapshots, mismatches, recovery plans
│   ├── scheduler/      ScheduledTask
│   ├── strategy/       Strategy config, actions
│   └── common/         Instrument, Money, Quote
├── application/        Use cases, port interfaces, pure services
│   ├── usecase/        CreateRun, SquareOff, ForceComplete, auth, broker
│   ├── port/           Repository and broker interfaces
│   └── service/        ReconciliationService, RunPersistenceService, etc.
├── runtime/            Live actors and market runtime
│   ├── orchestrator/   RunOrchestrator, RunCache, strategies
│   ├── market/         QuoteCache, TickDispatcher, InstrumentMaster
│   ├── registry/       TokenSubscriptionRegistry
│   ├── scheduler/      SchedulerPollerService, RunSchedulerService
│   ├── snapshot/       Dashboard snapshot builder and broadcaster
│   └── event/          Spring application events
├── infrastructure/     Adapters: JPA, Kite REST/WS
├── interfaces/         REST controllers, WebSocket config
└── shared/             Cross-cutting utilities, exceptions
```

### Dependency rules

```
interfaces   → application → domain
infrastructure → application ports (implements)
runtime      → domain + application ports
bootstrap    → wires everything
```

**Critical ADRs:**

| ADR | Rule |
|-----|------|
| [ADR-002](adr/ADR-002-single-writer-run-orchestrator.md) | Only `RunOrchestrator` mutates `Run`/`Leg` live state |
| [ADR-003](adr/ADR-003-no-broker-calls-in-transactions.md) | Broker API calls never inside `@Transactional` |
| [ADR-004](adr/ADR-004-postgresql-flyway-no-h2.md) | PostgreSQL + Flyway owns schema; Hibernate validates only |

---

## 3. Core domain model

### Aggregates

| Aggregate | File | Role |
|-----------|------|------|
| `Run` | [`domain/run/Run.java`](../backend/src/main/java/com/recurrentsolution/trading/domain/run/Run.java) | Root aggregate: strategy, P&L, status, config snapshot |
| `Leg` | [`domain/leg/Leg.java`](../backend/src/main/java/com/recurrentsolution/trading/domain/leg/Leg.java) | One position side (instrument, strike, entry/exit prices) |
| `BrokerOrder` | [`domain/order/BrokerOrder.java`](../backend/src/main/java/com/recurrentsolution/trading/domain/order/BrokerOrder.java) | Broker order record; optimistic-lock `version` field |
| `OptionPair` | [`domain/pair/OptionPair.java`](../backend/src/main/java/com/recurrentsolution/trading/domain/pair/OptionPair.java) | CE/PE pair grouping for phase spread |
| `ScheduledTask` | [`domain/scheduler/ScheduledTask.java`](../backend/src/main/java/com/recurrentsolution/trading/domain/scheduler/ScheduledTask.java) | ENTRY/EXIT wall-clock triggers |

Factories: `Run.create()` (legacy → `AWAITING_ENTRY`), `Run.createScheduled()` (phase spread → `SCHEDULED`). Reconstitution from JPA is adapter-only.

### Run status lifecycle

```mermaid
stateDiagram-v2
  [*] --> SCHEDULED: createScheduled
  [*] --> AWAITING_ENTRY: create legacy
  SCHEDULED --> ENTRY_IN_PROGRESS: scheduled ENTRY
  ENTRY_IN_PROGRESS --> ACTIVE: all entry fills
  AWAITING_ENTRY --> ACTIVE: tick entry fills
  ACTIVE --> SQUARING_OFF: square-off trigger
  SQUARING_OFF --> COMPLETED: all legs closed
  ACTIVE --> RECOVERY_PENDING: order failure or reconciliation mismatch
  RECOVERY_PENDING --> DEGRADED: recovery step failed
  RECOVERY_PENDING --> ACTIVE: recovery succeeded
  DEGRADED --> MANUAL_INTERVENTION_REQUIRED: unresolvable drift
  ACTIVE --> COMPLETED: force-complete
```

**`RunStatus.liveStatuses()`** — runs loaded into `RunCache` at startup and reconciled periodically:

`SCHEDULED`, `ENTRY_IN_PROGRESS`, `AWAITING_ENTRY`, `ACTIVE`, `SQUARING_OFF`, `RECOVERY_PENDING`, `DEGRADED`

Excluded: `COMPLETED`, `MANUAL_INTERVENTION_REQUIRED`

### Leg status progression

Typical happy path: `PENDING` → `ENTRY_ORDERED` → `ACTIVE` → `EXIT_ORDERED` → `CLOSED`

Failure: `FAILED` (entry rejected/cancelled). See [`LegStatus.java`](../backend/src/main/java/com/recurrentsolution/trading/domain/leg/LegStatus.java).

### Broker order status

Created as `PENDING_PLACEMENT` → placed at broker → `COMPLETE` / `REJECTED` / `CANCELLED`. See [`BrokerOrderStatus.java`](../backend/src/main/java/com/recurrentsolution/trading/domain/order/BrokerOrderStatus.java).

**Client tag:** first 20 hex characters of the internal order UUID (Kite max 20 chars). Used to correlate WS updates before `brokerOrderId` is known.

---

## 4. Concurrency and single-writer model

`RunOrchestrator` ([`RunOrchestrator.java`](../backend/src/main/java/com/recurrentsolution/trading/runtime/orchestrator/RunOrchestrator.java)) is the **only** component that mutates `Run`, `Leg`, and in-cache aggregates.

### Per-run executor

```java
ConcurrentHashMap<UUID, ExecutorService> runExecutors
```

Each run gets a dedicated single-thread executor. All tick evaluation, order processing, reconciliation, and square-off logic for that run is serialized. Different runs execute in parallel.

### WebSocket thread rule

`KiteWebSocketAdapter` runs on the Kite callback thread. It must **not** mutate domain objects. It:

1. Publishes `OrderUpdateEvent`
2. Dispatches ticks via `TickDispatcher` → `onTick`

Work is immediately submitted to per-run executors and the WS thread returns.

### Order update pipeline (single path)

The deprecated [`OrderUpdateHandler`](../backend/src/main/java/com/recurrentsolution/trading/application/service/OrderUpdateHandler.java) no longer listens for events. The sole path:

```
OrderUpdateEvent
  → BrokerOrderUpdateResolver.resolveOrRetry()   [lookup by brokerOrderId or clientTag, up to 3 retries @ 50ms]
  → executorFor(runId).submit(processOrderUpdate)
      → heal brokerOrderId if missing
      → OrderUpdateApplier.applyEventTransition()
      → RunPersistenceService.persistOrder()
      → advanceLegsAfterOrderSync()
```

[`OrderUpdateApplier`](../backend/src/main/java/com/recurrentsolution/trading/application/service/OrderUpdateApplier.java) handles `COMPLETE`, `UPDATE`, `REJECTED`, `CANCELLED` (null-safe `kiteStatus`).

### Tick evaluation coalescing (ADR-002)

Per run, an `EvalCoalescer` holds:

- `AtomicBoolean inProgress`
- `AtomicBoolean pending`

On each tick: if `inProgress` CAS succeeds, submit `evaluateRunOnTick`; else set `pending = true`. After eval, if `pending`, run one more eval. This bounds queue depth under fast ticks.

### Instrument filtering

`onTick` skips instruments not in `TokenSubscriptionRegistry.isSubscribed()`. Per run, only evaluates if `runSubscribesTo(runId, instrument)` — avoids unrelated runs on every index tick.

### Reconciliation coalescing

- `reconciliationInFlight` per run: duplicate `ReconciliationRequestedEvent` while in-flight merges the latest trigger
- **POST_EXECUTION grace:** 3 seconds after `placeEntryOrder` / `placeExitOrder` — skips reconciliation to avoid false mismatches from broker lag

### Persistence delegation

[`RunPersistenceService`](../backend/src/main/java/com/recurrentsolution/trading/application/service/RunPersistenceService.java) holds all `@Transactional` writes. The orchestrator delegates to it (fixes Spring self-invocation). `BrokerOrder` uses JPA `@Version`; `persistOrder` retries once on `OptimisticLockingFailureException`.

---

## 5. Application startup sequence

```mermaid
sequenceDiagram
  participant Spring as Spring Boot
  participant BSS as BrokerSessionBootstrap Order1
  participant KWS as KiteWebSocketAdapter
  participant RO as RunOrchestrator
  participant TSR as TokenSubscriptionRegistry

  Spring->>RO: PostConstruct loadLiveRunsAtStartup
  Note over RO: RunStatus.liveStatuses into RunCache
  Spring->>BSS: ApplicationReady Order1
  BSS->>KWS: SessionActivatedEvent per session
  KWS->>KWS: connect tick feed
  Spring->>RO: ApplicationReady Order2 registerSubscriptions
  RO->>TSR: register instruments per run
  Spring->>RO: ApplicationReady Order3 runStartupReconciliation
  RO->>RO: ReconciliationTrigger.STARTUP per cached run
```

| Phase | Component | File | Action |
|-------|-----------|------|--------|
| Bean init | `RunOrchestrator` | `runtime/orchestrator/RunOrchestrator.java` | `@PostConstruct loadLiveRunsAtStartup()` |
| Order 1 | `BrokerSessionBootstrapService` | `bootstrap/BrokerSessionBootstrapService.java` | Restore sessions; publish `SessionActivatedEvent` |
| — | `KiteWebSocketAdapter` | `infrastructure/broker/KiteWebSocketAdapter.java` | Connect WS on session activated |
| — | `BenchmarkIndexService` | `runtime/market/BenchmarkIndexService.java` | Refresh benchmark subscriptions |
| Order 2 | `RunOrchestrator` | — | `registerSubscriptionsForLoadedRuns()` |
| Order 3 | `RunOrchestrator` | — | `runStartupReconciliation()` |

### Background schedulers (after startup)

| Service | Interval | Action |
|---------|----------|--------|
| [`SchedulerPollerService`](../backend/src/main/java/com/recurrentsolution/trading/runtime/scheduler/SchedulerPollerService.java) | 30s | Publish `ScheduledTaskFiredEvent` for due tasks (does **not** mark FIRED — orchestrator does after success) |
| [`ReconciliationService`](../backend/src/main/java/com/recurrentsolution/trading/application/service/ReconciliationService.java) | 60s (configurable) | `ReconciliationRequestedEvent(PERIODIC)` for all live runs |
| [`DashboardSnapshotBroadcaster`](../backend/src/main/java/com/recurrentsolution/trading/runtime/snapshot/DashboardSnapshotBroadcaster.java) | 500ms | Push `/topic/dashboard` |

---

## 6. Run lifecycle flows

### A. Create run

```mermaid
sequenceDiagram
  participant UI as Frontend
  participant RC as RunController
  participant CR as CreateRunUseCase
  participant DB as PostgreSQL
  participant RO as RunOrchestrator

  UI->>RC: POST /v1/runs
  RC->>CR: execute(request, userId)
  alt PHASE_SPREAD
    CR->>CR: Run.createScheduled + registerScheduledTasks
  else Legacy
    CR->>CR: Run.create AWAITING_ENTRY
  end
  CR->>DB: save run + state transitions + audit
  CR->>RO: RunCreatedEvent
  RO->>RO: loadRunIntoCache + registerSubscriptions
  CR-->>UI: RunResponse 201
```

**Files:** [`CreateRunUseCase.java`](../backend/src/main/java/com/recurrentsolution/trading/application/usecase/CreateRunUseCase.java), [`RunCreatedEvent.java`](../backend/src/main/java/com/recurrentsolution/trading/runtime/event/RunCreatedEvent.java)

New runs enter `RunCache` immediately without server restart.

### B. Scheduled Phase Spread entry

```
SchedulerPollerService (30s poll)
  → ScheduledTaskFiredEvent(ENTRY)
  → RunOrchestrator.onScheduledTaskFired
      → handleScheduledEntry
          SCHEDULED → ENTRY_IN_PROGRESS
          strike selection (StrikeSelectionService + InstrumentMasterService)
          EnterSpreadEntryPlanner → 4 legs, 2 pairs, 4 pending orders
          RunPersistenceService.persistRunAndLegsPairsAndOrders
          beginSequentialEntry → placeEntryOrder (one leg at a time)
      → scheduledTaskRepository.markFired (only after success)
```

Exit orders follow the same sequential gating pattern during square-off and rolls.

### C. Tick evaluation (AWAITING_ENTRY and ACTIVE)

```
KiteWebSocketAdapter OnTicks
  → TickDispatcher.dispatch(quote)
      → QuoteCache.put
      → RunOrchestrator.onTick (filtered + coalesced)
          → evaluateRunOnTick(runId)
              → update unrealised P&L from QuoteCache
              → max-loss check → auto square-off if breached
              → strategy.evaluate(ctx, quotes)
              → dispatch StrategyAction
```

**Strategies:**

| Implementation | File | Used when |
|----------------|------|-----------|
| `PhaseSpreadStrategy` | `runtime/orchestrator/PhaseSpreadStrategy.java` | `PHASE_SPREAD` runs |
| `ShortStraddleStrategy` | `runtime/orchestrator/ShortStraddleStrategy.java` | Legacy strategies |

**Strategy actions:** `EnterSpreadAction`, `SquareOffAction`, `RollPairAction`, `ClosePairAction`, `RecoveryAction`, `NoOpAction`

### D. Square-off and completion

| Trigger | Mechanism |
|---------|-----------|
| Max-loss breach | `evaluateRunOnTick` → `handleSquareOff` |
| Strategy decision | `SquareOffAction` in tick eval |
| Manual REST | `POST /v1/runs/{id}/square-off` → `SquareOffRequestedEvent` |
| Scheduled exit | `ScheduledTaskFiredEvent(EXIT)` |
| Force complete | `POST /v1/runs/{id}/force-complete` → `ForceCompleteRequestedEvent` |

**Square-off:** `ACTIVE` → `SQUARING_OFF` → sequential exit orders → all legs `CLOSED` → `COMPLETED`

**Cache miss handling:** `onSquareOffRequested` and `handleForceComplete` load run/legs/pairs from DB if not in `RunCache`, then proceed (fixes newly created runs before restart).

**Force-complete:** Marks open legs `FAILED`, transitions run to `COMPLETED`, unsubscribes instruments, evicts cache, shuts down executor. Does **not** place broker exit orders.

---

## 7. Order placement and update pipeline

### Placement pattern (ADR-003)

```
1. BrokerOrder.createPendingPlacement()
2. RunPersistenceService.persistOrder()          [inside transaction]
3. brokerClient.placeOrder()                     [outside transaction]
4. order.recordPlaced(brokerOrderId)
5. leg.recordEntryOrderPlaced / recordExitOrderPlaced
6. RunPersistenceService.persistLegAndOrder()
7. lastOrderPlacementAt recorded
8. requestPostExecutionReconciliation()          [3s grace before reconcile runs]
```

On placement failure: `recordPlacementFailed` → `handleOrderFailure` → strategy may return `RecoveryAction` or `SquareOffAction`.

### Order update processing

`processOrderUpdate` on the run executor:

1. Heal `brokerOrderId` from event if DB row lacks it
2. `OrderUpdateApplier.applyEventTransition(order, event)`
3. Persist + audit if changed
4. `advanceLegsAfterOrderSync(order)`:
   - **COMPLETE + entry:** leg → `ACTIVE`; advance sequential entry; possibly `activateRunAfterEntry`
   - **COMPLETE + exit:** leg → `CLOSED`; advance square-off/roll/pair-close; possibly `completeRun`
   - **REJECTED:** `handleOrderFailure`
   - **CANCELLED:** `handleOrderCancelled` (exit → back to `ACTIVE`; entry → `FAILED`)

### Reconciliation inline advancement

During recovery `SYNC_STATUS`, after persisting order transitions from broker snapshot/API, the orchestrator calls `advanceLegsAfterOrderSync` **directly** — it does **not** republish `OrderUpdateEvent` (avoids duplicate processing).

---

## 8. Reconciliation and recovery engine

### Purpose

Detect drift between **application aggregate** (DB + cache) and **broker truth** (positions + orders). On mismatch, plan and execute recovery steps on the run executor.

### Triggers

| Trigger | Source |
|---------|--------|
| `STARTUP` | `RunOrchestrator.runStartupReconciliation()` |
| `PERIODIC` | `ReconciliationService.reconcileAllLiveRuns()` |
| `POST_EXECUTION` | After order placement (with 3s grace) |

### Comparison (pure, no mutation)

```
RunAggregateSnapshotBuilder.build(run)     → legs, orders from DB
BrokerStateSnapshotBuilder.buildForLegs()  → scoped positions + orders from Kite
ReconciliationService.reconcile()          → PositionComparator + OrderComparator
```

[`ReconciliationService`](../backend/src/main/java/com/recurrentsolution/trading/application/service/ReconciliationService.java) is pure comparison. It publishes `ReconciliationRequestedEvent`; execution is in the orchestrator.

### On mismatch

1. Audit mismatch.
2. **Debounce (detect-only triggers):** a healthy run is frozen only after `MISMATCH_CONFIRMATIONS_BEFORE_RECOVERY` (=2) consecutive mismatch cycles. A single transient mismatch (broker/WS fill-propagation lag, mid-roll state) is logged as "tentative" and re-verified on the next cycle. `MANUAL_RECOVERY` and `POST_EXECUTION` bypass the debounce and act immediately. The counter resets on the next MATCHED result.
3. If confirmed and not already in failure state → `RECOVERY_PENDING` + `recordRecoveryAttempt`
4. **Rebuild aggregate** after `recordRecoveryAttempt` (fixes stale `recoveryAttempts` in planner)
5. `RecoveryPlanner.plan(result, aggregate, trigger)` → `RecoveryPlan`
6. `executeRecoveryPlan` step by step (only for `MANUAL_RECOVERY`/`POST_EXECUTION`; `PERIODIC`/`STARTUP` are detect-only and await manual recovery)

### Session resume (daily token refresh)

When the user refreshes their Zerodha access token, `HandleZerodhaCallbackUseCase` publishes `SessionActivatedEvent`. `RunOrchestrator.onSessionActivated` then, for every live cached run, re-registers instrument subscriptions and requests a reconciliation — so runs resume and re-verify broker state without an application restart. (Also fires harmlessly at startup alongside the `ApplicationReady` hooks.)

### Recovery step types

| `RecoveryStepType` | Orchestrator action |
|--------------------|---------------------|
| `SYNC_STATUS` | Sync order status from broker; `advanceLegsAfterOrderSync` inline |
| `IMPORT_POSITION` | Heal leg from broker position |
| `IMPORT_ORDER` | Import missing broker order |
| `SYNC_QUANTITY` | Align fill quantities |
| `MARK_COMPLETED` | Broker flat during square-off → complete run |
| `REBUILD_MEMORY` | `refreshRunCacheFromDb()` |
| `MANUAL_INTERVENTION` | → `MANUAL_INTERVENTION_REQUIRED`, halt tick eval |
| `CLOSE_ORPHAN_POSITION` | Logged only (not automated; unsafe without run context) |

`ReconciliationTimestampHolder` exposes `lastReconciliationAt` on the dashboard snapshot.

---

## 9. Persistence and caching

### Port → adapter pattern

| Port | Adapter package | Entity |
|------|-----------------|--------|
| `RunRepository` | `infrastructure/persistence/run/` | `RunJpaEntity` |
| `RunStateRepository` | (with run adapter) | `RunStateJpaEntity` |
| `LegRepository` | `infrastructure/persistence/leg/` | `LegJpaEntity` |
| `BrokerOrderRepository` | `infrastructure/persistence/order/` | `BrokerOrderJpaEntity` |
| `OptionPairRepository` | `infrastructure/persistence/pair/` | `OptionPairJpaEntity` |
| `ScheduledTaskRepository` | `infrastructure/persistence/scheduler/` | `ScheduledTaskJpaEntity` |
| `AuditEventRepository` | `infrastructure/persistence/audit/` | `AuditEventJpaEntity` |
| `BrokerSessionRepository` | `infrastructure/persistence/session/` | `BrokerSessionJpaEntity` |

Migrations: `backend/src/main/resources/db/migration/` (e.g. V3 run tables, V25 `broker_order.version`).

### RunPersistenceService

Transactional facade used by the orchestrator:

- `persistRunStateTransitions`, `persistRunAndLegsAndOrders`, `persistRunAndLegsPairsAndOrders`
- `persistLeg`, `persistOrder`, `persistLegAndOrder`, `persistRollOpening`, `persistPair`
- Drains `Run.drainPendingStateTransitions()` → `RunStateRepository`
- Syncs optimistic-lock versions before save; acknowledges versions after save

### RunCache

[`RunCache.java`](../backend/src/main/java/com/recurrentsolution/trading/runtime/orchestrator/RunCache.java) — `ConcurrentHashMap<UUID, RunSnapshot>` where:

```java
record RunSnapshot(Run run, List<Leg> legs, List<OptionPair> pairs)
```

- **Single writer:** only orchestrator mutates cached `Run`/`Leg` objects
- `refreshRunCacheFromDb`: reload from DB, recompute `unrealisedPnl` from `QuoteCache`, then `put`
- Completed runs are evicted from cache; they disappear from WS dashboard but remain in REST/DB

### QuoteCache

In-memory latest quote per instrument. Updated by `TickDispatcher` on every tick. Used for P&L, strategy evaluation, and dashboard leg LTP.

---

## 10. REST API and use-case map

Base URL: `http://localhost:8080/api` (context path `/api` in [`application.yml`](../backend/src/main/resources/application.yml))

Authentication: JWT Bearer on all `/v1/*` routes.

### Run endpoints

[`RunController.java`](../backend/src/main/java/com/recurrentsolution/trading/interfaces/rest/RunController.java)

| Method | Path | Use case | Orchestrator |
|--------|------|----------|--------------|
| `POST` | `/v1/runs` | `CreateRunUseCase` | `RunCreatedEvent` |
| `GET` | `/v1/runs` | `RunQueryService.findAllRuns` | — |
| `GET` | `/v1/runs/{id}` | `RunQueryService.findRunById` | — |
| `POST` | `/v1/runs/{id}/square-off` | `SquareOffRunUseCase` | `SquareOffRequestedEvent` |
| `POST` | `/v1/runs/{id}/force-complete` | `ForceCompleteRunUseCase` | `ForceCompleteRequestedEvent` |
| `GET` | `/v1/runs/{id}/legs` | `RunQueryService.findLegsByRunId` | — |
| `GET` | `/v1/runs/{id}/orders` | `RunQueryService.findOrdersByRunId` | — |
| `GET` | `/v1/runs/{id}/audit` | `RunQueryService.findAuditEventsByRunId` | — |

**Rule:** Controllers are thin. No controller calls orchestrator directly. Mutations that affect live trading always go through Spring events → run executor.

### Other controllers

| Controller | Prefix | Purpose |
|------------|--------|---------|
| `AuthController` | `/v1/auth` | Signup, login |
| `BrokerController` | `/v1/broker` | Credentials, OAuth, session status |
| `StrategyController` | `/v1/strategies` | Strategy config CRUD |
| `MarketDataController` | `/v1/market-data` | Nearest expiry, etc. |
| `AuditController` | `/v1/audit` | Global audit log |
| `SystemController` | `/v1/system` | Health, ping |

### Broker OAuth → live trading

```
HandleZerodhaCallbackUseCase
  → persist BrokerSession
  → SessionActivatedEvent
  → KiteWebSocketAdapter.connect()
  → BenchmarkIndexService.refreshSubscriptions()
```

---

## 11. Frontend architecture and data sync

### Routing

[`frontend/src/App.tsx`](../frontend/src/App.tsx)

| Path | Page | Purpose |
|------|------|---------|
| `/dashboard` | `DashboardPage` | Live P&L, index ticks, run summary |
| `/runs` | `RunsPage` | List + create run |
| `/runs/:id` | `RunDetailPage` | Single run detail, force-complete |
| `/logs` | `LogsPage` | Global audit |
| `/settings` | `SettingsPage` | Broker, strategy, WS connection |
| `/login`, `/signup` | Auth pages | JWT acquisition |

Protected routes use [`ProtectedRoute.tsx`](../frontend/src/components/auth/ProtectedRoute.tsx). Layout auto-connects WebSocket via `useWebSocketConnection()`.

### Dual data model

```mermaid
flowchart TB
  subgraph backend [Backend]
    PG[(PostgreSQL)]
    RC[RunCache]
  end
  subgraph frontend [Frontend]
    RQ[React Query useRuns]
    WS[Zustand wsStore]
    UI[Pages]
  end

  PG -->|REST| RQ
  RC -->|STOMP 500ms| WS
  RQ -->|status badges metadata| UI
  WS -->|live PnL LTP indices| UI
```

| Concern | Source | Used for |
|---------|--------|----------|
| Run status, metadata | React Query (`useRun`, `useRuns`) | `RunStatusBadge`, list headers |
| Live P&L, leg LTP | WebSocket `runSnapshots` | `PnlDisplay`, `RunDetailPage` legs |
| Index quotes | WebSocket `dashboardSnapshot.indices` | `IndexTickerBar` |
| Broker/WS health | WebSocket snapshot flags | Dashboard status indicators |

**Note:** WebSocket snapshots include `status`, but UI badges currently read REST `run.status`. Status changes appear on React Query refetch (15–30s stale), not instantly from WS.

### WebSocket store

[`frontend/src/store/wsStore.ts`](../frontend/src/store/wsStore.ts)

- Connects via SockJS to `env.wsUrl` (default `/api/ws`)
- Subscribes to `/topic/dashboard` only
- Merges `snapshot.runs[]` into `runSnapshots` Map

### Run hooks

[`frontend/src/hooks/useRuns.ts`](../frontend/src/hooks/useRuns.ts)

| Hook | API | Cache behaviour |
|------|-----|-----------------|
| `useCreateRun` | `POST /v1/runs` | Sets detail + invalidates list |
| `useSquareOffRun` | `POST /v1/runs/{id}/square-off` | Updates detail (hook exists; no UI button yet) |
| `useForceCompleteRun` | `POST /v1/runs/{id}/force-complete` | Invalidates list/detail/legs (no optimistic `COMPLETED`) |

### API client

[`frontend/src/services/runService.ts`](../frontend/src/services/runService.ts) — Axios with JWT from auth store. Dev proxy in `vite.config.ts` forwards `/api` → `localhost:8080`.

---

## 12. Event catalog, configuration, and operational notes

### Spring application events

| Event | File | Publishers | Listeners |
|-------|------|------------|-----------|
| `SessionActivatedEvent` | `runtime/event/SessionActivatedEvent.java` | `BrokerSessionBootstrapService`, `HandleZerodhaCallbackUseCase` | `KiteWebSocketAdapter`, `BenchmarkIndexService`, `RunOrchestrator.onSessionActivated` (re-subscribe + reconcile live runs after daily token refresh) |
| `SessionExpiredEvent` | `runtime/event/SessionExpiredEvent.java` | Session invalidation | `KiteWebSocketAdapter` (disconnect) |
| `RunCreatedEvent` | `runtime/event/RunCreatedEvent.java` | `CreateRunUseCase` | `RunOrchestrator.onRunCreated` |
| `ScheduledTaskFiredEvent` | `runtime/event/ScheduledTaskFiredEvent.java` | `SchedulerPollerService` | `RunOrchestrator.onScheduledTaskFired` |
| `OrderUpdateEvent` | `runtime/event/OrderUpdateEvent.java` | `KiteWebSocketAdapter` | `RunOrchestrator.onOrderUpdate` |
| `ReconciliationRequestedEvent` | `runtime/event/ReconciliationRequestedEvent.java` | `ReconciliationService` | `RunOrchestrator.onReconciliationRequested` |
| `SquareOffRequestedEvent` | nested in `SquareOffRunUseCase` | `SquareOffRunUseCase` | `RunOrchestrator.onSquareOffRequested` |
| `ForceCompleteRequestedEvent` | nested in `ForceCompleteRunUseCase` | `ForceCompleteRunUseCase` | `RunOrchestrator.onForceCompleteRequested` |

### Configuration keys

From [`application.yml`](../backend/src/main/resources/application.yml):

| Key | Default | Purpose |
|-----|---------|---------|
| `app.trading.websocket.snapshot-interval-ms` | `500` | Dashboard STOMP broadcast interval |
| `app.trading.reconciliation.interval-ms` | `60000` | Periodic reconciliation |
| `app.trading.benchmark-indices` | NIFTY, SENSEX, VIX | Always-subscribed index tokens |
| `server.servlet.context-path` | `/api` | REST + WS base path |
| `spring.datasource.url` | `localhost:5432/trading_db` | PostgreSQL |

### Testing

- **Unit tests:** `RunOrchestrator*` tests inject synchronous executors via reflection (`RunOrchestratorTestSupport`)
- **Reconciliation:** `ReconciliationServiceTest`, `RunOrchestratorReconciliationTest`, `ReconciliationCrashScenarioTest`
- **Integration:** `TradingPlatformApplicationTest`, `FlywayMigrationTest` require Docker (Testcontainers)

Run focused unit tests:

```bash
cd backend
mvn test -Dtest='!TradingPlatformApplicationTest,!FlywayMigrationTest,!*Integration*'
```

### Known limitations and future work

| Item | Status |
|------|--------|
| `useSquareOffRun` hook | Implemented; no UI button wired |
| `GET /v1/runs/{id}/states` | Frontend service exists; backend route not implemented |
| Per-run WS topic `/topic/run/{id}` | Mentioned in WS config; not broadcast or consumed |
| Live status from WebSocket | Available in snapshot; UI uses REST for badges |
| Account-level orphan positions | Reconciliation logs only; no auto-close without run context |
| `OrderUpdateHandler` | Deprecated stub; safe to remove when wiring is cleaned up |

### Race-condition remediation summary

The following consistency fixes are in production code:

1. Single order-update pipeline (no duplicate `resolveOrRetry`)
2. `RunCreatedEvent` cache bootstrap on create
3. Square-off DB fallback on cache miss
4. Reconciliation in-flight coalescing + POST_EXECUTION grace
5. Stale aggregate rebuild before recovery planning
6. `RunPersistenceService` transactional writes + `BrokerOrder` optimistic locking
7. ADR-002 tick coalescing + instrument-filtered `onTick`
8. `refreshRunCacheFromDb` P&L preservation
9. Ordered startup listeners; scheduler marks FIRED after orchestrator success
10. Immutable dashboard snapshot reads; no optimistic force-complete in frontend

---

## Related documentation

- [README.md](../README.md) — quick start and prerequisites
- [ADR-001: Hexagonal Architecture](adr/ADR-001-hexagonal-architecture.md)
- [ADR-002: Single Writer RunOrchestrator](adr/ADR-002-single-writer-run-orchestrator.md)
- [ADR-003: No Broker Calls in Transactions](adr/ADR-003-no-broker-calls-in-transactions.md)
- [ADR-004: PostgreSQL + Flyway](adr/ADR-004-postgresql-flyway-no-h2.md)
