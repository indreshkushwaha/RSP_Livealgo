# Run Lifecycle Architecture - Phase 1: Scheduler Integration

## Executive Summary

This document outlines the architectural plan for Phase 1 of the Run Lifecycle transformation. The goal is to shift from immediate run execution to a **scheduler-based lifecycle** where runs are created in `SCHEDULED` state and automatically triggered at configured times.

**Current State:** Runs start in `AWAITING_ENTRY` and immediately begin tick evaluation.

**Target State:** Runs start in `SCHEDULED`, wait for entry scheduler to fire, transition through `ENTRY_IN_PROGRESS`, then become `ACTIVE`.

---

## Current Implementation Status

### ✅ Already Implemented

The following components are **already in place** and working:

1. **Domain Layer**
   - ✅ [`RunStatus`](backend/src/main/java/com/recurrentsolution/trading/domain/run/RunStatus.java) - Contains `SCHEDULED` and `ENTRY_IN_PROGRESS` states
   - ✅ [`Run.java`](backend/src/main/java/com/recurrentsolution/trading/domain/run/Run.java) - Has `createScheduled()` factory method, `configSnapshotId`, and `configSnapshot` fields
   - ✅ [`ScheduledTask`](backend/src/main/java/com/recurrentsolution/trading/domain/scheduler/ScheduledTask.java) - Domain entity for scheduled tasks
   - ✅ [`TaskType`](backend/src/main/java/com/recurrentsolution/trading/domain/scheduler/TaskType.java) - ENTRY, EXIT enums
   - ✅ [`TaskStatus`](backend/src/main/java/com/recurrentsolution/trading/domain/scheduler/TaskStatus.java) - PENDING, FIRED, CANCELLED enums
   - ✅ State machine transitions in `Run.VALID_TRANSITIONS` include new states

2. **Application Layer**
   - ✅ [`ScheduledTaskRepository`](backend/src/main/java/com/recurrentsolution/trading/application/port/ScheduledTaskRepository.java) - Port interface
   - ✅ [`StrategySnapshotService`](backend/src/main/java/com/recurrentsolution/trading/application/service/StrategySnapshotService.java) - Creates config snapshots
   - ✅ [`CreateRunUseCase`](backend/src/main/java/com/recurrentsolution/trading/application/usecase/CreateRunUseCase.java) - Partially updated to use `Run.createScheduled()`

3. **Infrastructure Layer**
   - ✅ [`V19__create_scheduled_task.sql`](backend/src/main/resources/db/migration/V19__create_scheduled_task.sql) - Database table
   - ✅ [`V20__add_scheduled_status_to_run.sql`](backend/src/main/resources/db/migration/V20__add_scheduled_status_to_run.sql) - Run table updates
   - ✅ [`ScheduledTaskJpaEntity`](backend/src/main/java/com/recurrentsolution/trading/infrastructure/persistence/scheduler/ScheduledTaskJpaEntity.java) - JPA entity
   - ✅ [`ScheduledTaskPersistenceAdapter`](backend/src/main/java/com/recurrentsolution/trading/infrastructure/persistence/scheduler/ScheduledTaskPersistenceAdapter.java) - Repository implementation
   - ✅ [`RunJpaEntity`](backend/src/main/java/com/recurrentsolution/trading/infrastructure/persistence/run/RunJpaEntity.java) - Has `configSnapshotId` and `configSnapshot` columns

4. **Runtime Layer**
   - ✅ [`RunSchedulerService`](backend/src/main/java/com/recurrentsolution/trading/runtime/scheduler/RunSchedulerService.java) - Registers scheduled tasks
   - ✅ [`SchedulerPollerService`](backend/src/main/java/com/recurrentsolution/trading/runtime/scheduler/SchedulerPollerService.java) - Polls and fires tasks
   - ✅ [`ScheduledTaskFiredEvent`](backend/src/main/java/com/recurrentsolution/trading/runtime/event/ScheduledTaskFiredEvent.java) - Event record
   - ✅ [`RunOrchestrator`](backend/src/main/java/com/recurrentsolution/trading/runtime/orchestrator/RunOrchestrator.java) - Loads `SCHEDULED` runs at startup

### ❌ Missing Components

The following are **NOT yet implemented** and need to be added:

1. **Critical Bug in CreateRunUseCase**
   - ❌ Line 104-113: Parameters passed to `Run.createScheduled()` are in **wrong order**
   - Current: `(strategyName, targetInstrument, expiryDate, maxLossLimit, lotSize, qtyPerLot, createdBy, snapshotId, config)`
   - Expected: `(strategyName, targetInstrument, expiryDate, maxLossLimit, lotSize, qtyPerLot, snapshotId, config, createdBy)`
   - **Impact:** This will cause runtime errors when creating scheduled runs

2. **RunOrchestrator Event Handler**
   - ❌ No `@EventListener` for `ScheduledTaskFiredEvent`
   - ❌ No entry orchestration logic (strike resolution, leg creation, order placement)
   - ❌ No exit orchestration logic (square-off on exit trigger)

3. **Strike Resolution Service**
   - ❌ No service to resolve ATM strikes at entry time
   - ❌ No logic to create legs based on resolved strikes

4. **Persistence Adapter Updates**
   - ❌ `RunPersistenceAdapter` doesn't serialize/deserialize `PhaseSpreadConfig` to/from JSONB
   - ❌ No converter for `PhaseSpreadConfig` ↔ JSON string

5. **Frontend Simplification**
   - ❌ `CreateRunModal` still sends all parameters
   - ❌ Should only send `{ "strategy": "PHASE_SPREAD" }`

---

## Architecture Design

### State Machine Flow

```mermaid
stateDiagram-v2
    [*] --> SCHEDULED: CreateRunUseCase
    SCHEDULED --> ENTRY_IN_PROGRESS: SchedulerPollerService fires ENTRY task
    ENTRY_IN_PROGRESS --> ACTIVE: All entry orders filled
    ENTRY_IN_PROGRESS --> RECOVERY_PENDING: Order placement fails
    ACTIVE --> SQUARING_OFF: Exit scheduler fires OR stoploss breach
    SQUARING_OFF --> COMPLETED: All exit orders filled
    SQUARING_OFF --> RECOVERY_PENDING: Exit order fails
    RECOVERY_PENDING --> ACTIVE: Recovery succeeds
    RECOVERY_PENDING --> DEGRADED: Recovery fails
    DEGRADED --> MANUAL_INTERVENTION_REQUIRED: Unresolvable
    MANUAL_INTERVENTION_REQUIRED --> SQUARING_OFF: Manual override
    COMPLETED --> [*]
```

### Sequence Diagram: Run Creation

```mermaid
sequenceDiagram
    participant User
    participant RunController
    participant CreateRunUseCase
    participant StrategySnapshotService
    participant GetNearestExpiryUseCase
    participant RunSchedulerService
    participant DB

    User->>RunController: POST /v1/runs {"strategy":"PHASE_SPREAD"}
    RunController->>CreateRunUseCase: execute(request, userId)
    CreateRunUseCase->>StrategySnapshotService: createSnapshot(userId, PHASE_SPREAD)
    StrategySnapshotService-->>CreateRunUseCase: PhaseSpreadConfig snapshot
    CreateRunUseCase->>GetNearestExpiryUseCase: getNearestSensexExpiry()
    GetNearestExpiryUseCase-->>CreateRunUseCase: expiryDate
    CreateRunUseCase->>DB: persist Run (SCHEDULED) + config snapshot
    CreateRunUseCase->>RunSchedulerService: registerScheduledTasks(run, config)
    RunSchedulerService->>DB: INSERT scheduled_task (ENTRY + EXIT)
    CreateRunUseCase-->>RunController: RunResponse
    RunController-->>User: 201 Created {runId, status: SCHEDULED}
```

### Sequence Diagram: Entry Trigger

```mermaid
sequenceDiagram
    participant SchedulerPoller
    participant EventBus
    participant RunOrchestrator
    participant StrikeResolver
    participant BrokerClient
    participant DB

    SchedulerPoller->>DB: findPendingBefore(now)
    DB-->>SchedulerPoller: [ScheduledTask(ENTRY)]
    SchedulerPoller->>DB: markFired(taskId)
    SchedulerPoller->>EventBus: publish ScheduledTaskFiredEvent
    EventBus->>RunOrchestrator: onScheduledTaskFired(event)
    RunOrchestrator->>DB: load Run + config snapshot
    RunOrchestrator->>RunOrchestrator: transitionTo(ENTRY_IN_PROGRESS)
    RunOrchestrator->>StrikeResolver: resolveATMStrikes(SENSEX, expiry)
    StrikeResolver-->>RunOrchestrator: [callStrike, putStrike]
    RunOrchestrator->>DB: create Leg entities (PENDING_ENTRY)
    RunOrchestrator->>BrokerClient: placeOrder(callLeg)
    BrokerClient-->>RunOrchestrator: orderId
    RunOrchestrator->>DB: persist BrokerOrder (PENDING_PLACEMENT)
    Note over RunOrchestrator: Order fills handled by existing OrderUpdateEvent flow
    RunOrchestrator->>RunOrchestrator: transitionTo(ACTIVE) when all filled
```

### Sequence Diagram: Exit Trigger

```mermaid
sequenceDiagram
    participant SchedulerPoller
    participant EventBus
    participant RunOrchestrator
    participant BrokerClient
    participant DB

    SchedulerPoller->>DB: findPendingBefore(now)
    DB-->>SchedulerPoller: [ScheduledTask(EXIT)]
    SchedulerPoller->>DB: markFired(taskId)
    SchedulerPoller->>EventBus: publish ScheduledTaskFiredEvent
    EventBus->>RunOrchestrator: onScheduledTaskFired(event)
    RunOrchestrator->>DB: load Run + Legs
    RunOrchestrator->>RunOrchestrator: transitionTo(SQUARING_OFF)
    RunOrchestrator->>BrokerClient: placeOrder(exitCallLeg)
    RunOrchestrator->>BrokerClient: placeOrder(exitPutLeg)
    Note over RunOrchestrator: Exit fills handled by existing OrderUpdateEvent flow
    RunOrchestrator->>RunOrchestrator: transitionTo(COMPLETED) when all closed
```

---

## Component Design

### 1. Fix CreateRunUseCase Parameter Bug

**File:** [`backend/src/main/java/com/recurrentsolution/trading/application/usecase/CreateRunUseCase.java`](backend/src/main/java/com/recurrentsolution/trading/application/usecase/CreateRunUseCase.java)

**Issue:** Lines 104-113 pass parameters in wrong order to `Run.createScheduled()`

**Fix:**
```java
// BEFORE (WRONG):
run = Run.createScheduled(
        strategyName,
        targetInstrument,
        expiryDate,
        Money.of(maxLoss),
        lotSize,
        qtyPerLot,
        createdBy,        // ❌ Wrong position
        snapshotId,       // ❌ Wrong position
        config            // ❌ Wrong position
);

// AFTER (CORRECT):
run = Run.createScheduled(
        strategyName,
        targetInstrument,
        expiryDate,
        Money.of(maxLoss),
        lotSize,
        qtyPerLot,
        snapshotId,       // ✅ Correct position
        config,           // ✅ Correct position
        createdBy         // ✅ Correct position
);
```

### 2. RunOrchestrator Event Handler

**File:** [`backend/src/main/java/com/recurrentsolution/trading/runtime/orchestrator/RunOrchestrator.java`](backend/src/main/java/com/recurrentsolution/trading/runtime/orchestrator/RunOrchestrator.java)

**New Method:**
```java
@EventListener
@Transactional
public void onScheduledTaskFired(ScheduledTaskFiredEvent event) {
    log.info("RunOrchestrator: received ScheduledTaskFiredEvent runId={} type={}",
            event.runId(), event.taskType());

    Run run = runRepository.findById(event.runId())
            .orElseThrow(() -> new EntityNotFoundException("Run not found: " + event.runId()));

    switch (event.taskType()) {
        case ENTRY -> handleEntryTrigger(run);
        case EXIT -> handleExitTrigger(run);
    }
}

private void handleEntryTrigger(Run run) {
    // 1. Transition SCHEDULED → ENTRY_IN_PROGRESS
    run.transitionTo(RunStatus.ENTRY_IN_PROGRESS, "SCHEDULER", "Entry time reached");
    runRepository.save(run);
    runStateRepository.saveAll(run.drainPendingStateTransitions());

    // 2. Resolve ATM strikes
    PhaseSpreadConfig config = run.configSnapshot();
    List<ResolvedStrike> strikes = strikeResolver.resolveATMStrikes(
            run.targetInstrument(),
            run.expiryDate(),
            config
    );

    // 3. Create legs
    List<Leg> legs = new ArrayList<>();
    for (int i = 0; i < strikes.size(); i++) {
        ResolvedStrike strike = strikes.get(i);
        Leg leg = Leg.create(
                run.id(),
                i + 1,
                strike.instrument(),
                strike.side(),
                run.totalQuantity(),
                run.brokerSessionId()
        );
        legs.add(leg);
    }
    legRepository.saveAll(legs);

    // 4. Place entry orders (existing placeEntryOrders logic)
    for (Leg leg : legs) {
        placeEntryOrder(run, leg);
    }

    // 5. Update cache
    runCache.put(run, legs);

    // 6. Subscribe to market data
    Set<Instrument> instruments = legs.stream()
            .map(Leg::instrument)
            .collect(Collectors.toSet());
    subscriptionRegistry.register(run.id(), instruments);

    auditRepository.save(AuditEvent.runEntryTriggered(run.id(), "Entry scheduler fired"));
}

private void handleExitTrigger(Run run) {
    // 1. Transition ACTIVE → SQUARING_OFF
    run.transitionTo(RunStatus.SQUARING_OFF, "SCHEDULER", "Exit time reached");
    runRepository.save(run);
    runStateRepository.saveAll(run.drainPendingStateTransitions());

    // 2. Square off all legs (existing logic)
    List<Leg> legs = legRepository.findByRunIdOrderByLegNumber(run.id());
    for (Leg leg : legs) {
        if (leg.status() == LegStatus.ACTIVE) {
            placeExitOrder(run, leg);
        }
    }

    auditRepository.save(AuditEvent.runExitTriggered(run.id(), "Exit scheduler fired"));
}
```

### 3. Strike Resolution Service

**New File:** `backend/src/main/java/com/recurrentsolution/trading/runtime/orchestrator/StrikeResolver.java`

```java
package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.common.TransactionSide;
import com.recurrentsolution.trading.domain.leg.OptionType;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import com.recurrentsolution.trading.runtime.market.QuoteCache;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Component
public class StrikeResolver {

    private final QuoteCache quoteCache;

    public StrikeResolver(QuoteCache quoteCache) {
        this.quoteCache = quoteCache;
    }

    public List<ResolvedStrike> resolveATMStrikes(
            String targetInstrument,
            LocalDate expiryDate,
            PhaseSpreadConfig config) {

        // 1. Get current spot price
        Money spotPrice = quoteCache.getSpotPrice(targetInstrument)
                .orElseThrow(() -> new IllegalStateException(
                        "No spot price available for " + targetInstrument));

        // 2. Round to nearest strike (SENSEX strikes are in multiples of 100)
        int strikeInterval = 100;
        int atmStrike = Math.round(spotPrice.amount().floatValue() / strikeInterval) * strikeInterval;

        // 3. Create instruments for ATM call and put
        List<ResolvedStrike> strikes = new ArrayList<>();

        // ATM Call - SELL
        Instrument callInstrument = new Instrument(
                targetInstrument + expiryDate.toString() + atmStrike + "CE",
                0L, // token will be resolved by broker client
                targetInstrument,
                OptionType.CALL,
                atmStrike,
                expiryDate
        );
        strikes.add(new ResolvedStrike(callInstrument, TransactionSide.SELL));

        // ATM Put - SELL
        Instrument putInstrument = new Instrument(
                targetInstrument + expiryDate.toString() + atmStrike + "PE",
                0L,
                targetInstrument,
                OptionType.PUT,
                atmStrike,
                expiryDate
        );
        strikes.add(new ResolvedStrike(putInstrument, TransactionSide.SELL));

        return strikes;
    }

    public record ResolvedStrike(Instrument instrument, TransactionSide side) {}
}
```

### 4. RunPersistenceAdapter Config Snapshot Handling

**File:** [`backend/src/main/java/com/recurrentsolution/trading/infrastructure/persistence/run/RunPersistenceAdapter.java`](backend/src/main/java/com/recurrentsolution/trading/infrastructure/persistence/run/RunPersistenceAdapter.java)

**Updates Needed:**

```java
// In toEntity() method:
if (run.configSnapshot() != null) {
    entity.setConfigSnapshotId(run.configSnapshotId());
    entity.setConfigSnapshot(serializeConfig(run.configSnapshot()));
}

// In toDomain() method:
PhaseSpreadConfig configSnapshot = null;
if (entity.getConfigSnapshot() != null) {
    configSnapshot = deserializeConfig(entity.getConfigSnapshot());
}

// Helper methods:
private String serializeConfig(PhaseSpreadConfig config) {
    try {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        return mapper.writeValueAsString(config);
    } catch (JsonProcessingException e) {
        throw new RuntimeException("Failed to serialize PhaseSpreadConfig", e);
    }
}

private PhaseSpreadConfig deserializeConfig(String json) {
    try {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        return mapper.readValue(json, PhaseSpreadConfig.class);
    } catch (JsonProcessingException e) {
        throw new RuntimeException("Failed to deserialize PhaseSpreadConfig", e);
    }
}
```

### 5. Frontend Simplification

**File:** `frontend/src/components/run/CreateRunModal.tsx`

**Current Request:**
```typescript
{
  "strategyName": "PhasedSpread",
  "targetInstrument": "SENSEX",
  "expiryDate": "2026-06-09",
  "maxLossLimit": 10000,
  "lotSize": 1,
  "quantityPerLot": 20
}
```

**New Request:**
```typescript
{
  "strategy": "PHASE_SPREAD"
}
```

**Implementation:**
- Remove all input fields except strategy selector
- Display resolved config values as **read-only** (fetched from user's strategy config)
- Show: expiry date, stoploss amount, lot size, entry time, exit time
- Submit only `{ strategy: "PHASE_SPREAD" }`

---

## Implementation Checklist

### Phase 1A: Critical Bug Fixes

- [ ] **Fix CreateRunUseCase parameter ordering bug** (lines 104-113)
  - File: `backend/src/main/java/com/recurrentsolution/trading/application/usecase/CreateRunUseCase.java`
  - Change parameter order to match `Run.createScheduled()` signature
  - Test: Create a scheduled run and verify no runtime errors

### Phase 1B: RunOrchestrator Event Handler

- [ ] **Add @EventListener for ScheduledTaskFiredEvent**
  - File: `backend/src/main/java/com/recurrentsolution/trading/runtime/orchestrator/RunOrchestrator.java`
  - Method: `onScheduledTaskFired(ScheduledTaskFiredEvent event)`
  - Dispatch to `handleEntryTrigger()` or `handleExitTrigger()`

- [ ] **Implement handleEntryTrigger() method**
  - Transition `SCHEDULED` → `ENTRY_IN_PROGRESS`
  - Resolve ATM strikes using `StrikeResolver`
  - Create `Leg` entities
  - Place entry orders via `BrokerClient`
  - Update `RunCache` and `TokenSubscriptionRegistry`
  - Emit audit event

- [ ] **Implement handleExitTrigger() method**
  - Transition `ACTIVE` → `SQUARING_OFF`
  - Load all active legs
  - Place exit orders for each leg
  - Emit audit event

### Phase 1C: Strike Resolution Service

- [ ] **Create StrikeResolver component**
  - File: `backend/src/main/java/com/recurrentsolution/trading/runtime/orchestrator/StrikeResolver.java`
  - Method: `resolveATMStrikes(targetInstrument, expiryDate, config)`
  - Get spot price from `QuoteCache`
  - Round to nearest strike interval (100 for SENSEX)
  - Create `Instrument` objects for ATM call and put
  - Return `List<ResolvedStrike>`

- [ ] **Add ResolvedStrike record**
  - Record: `ResolvedStrike(Instrument instrument, TransactionSide side)`

### Phase 1D: Persistence Layer Updates

- [ ] **Update RunPersistenceAdapter**
  - File: `backend/src/main/java/com/recurrentsolution/trading/infrastructure/persistence/run/RunPersistenceAdapter.java`
  - Add `serializeConfig(PhaseSpreadConfig)` method
  - Add `deserializeConfig(String)` method
  - Update `toEntity()` to serialize config snapshot
  - Update `toDomain()` to deserialize config snapshot
  - Add Jackson `ObjectMapper` with `JavaTimeModule`

- [ ] **Add PhaseSpreadConfig JSON annotations**
  - File: `backend/src/main/java/com/recurrentsolution/trading/domain/strategy/config/PhaseSpreadConfig.java`
  - Verify Jackson can serialize/deserialize (add `@JsonCreator` if needed)

### Phase 1E: Frontend Simplification

- [ ] **Simplify CreateRunModal**
  - File: `frontend/src/components/run/CreateRunModal.tsx`
  - Remove input fields: targetInstrument, expiryDate, maxLossLimit, lotSize, quantityPerLot
  - Keep only strategy selector (dropdown or radio)
  - Fetch user's strategy config on mount
  - Display resolved values as read-only text
  - Submit only `{ strategy: "PHASE_SPREAD" }`

- [ ] **Update CreateRunModal UI**
  - Show "Scheduled Run Configuration" section
  - Display: Entry Time, Exit Time, Expiry Date, Stoploss Amount, Lot Size
  - Add info tooltip: "These values are from your saved strategy configuration"

### Phase 1F: Testing

- [ ] **Unit Tests**
  - Test `StrikeResolver.resolveATMStrikes()`
  - Test `RunOrchestrator.handleEntryTrigger()`
  - Test `RunOrchestrator.handleExitTrigger()`
  - Test config serialization/deserialization

- [ ] **Integration Tests**
  - Test full flow: Create run → Scheduler fires → Entry orders placed
  - Test exit trigger flow
  - Test state transitions
  - Test audit events

- [ ] **Manual Testing**
  - Create a scheduled run via UI
  - Verify run is in `SCHEDULED` state
  - Wait for entry time (or manually fire task)
  - Verify transition to `ENTRY_IN_PROGRESS`
  - Verify legs created and orders placed
  - Verify transition to `ACTIVE` after fills
  - Wait for exit time
  - Verify transition to `SQUARING_OFF` → `COMPLETED`

---

## Architecture Decisions

### ADR-005: Scheduler-Based Run Lifecycle

**Context:** Runs currently start immediately in `AWAITING_ENTRY`. Users want to schedule runs for future execution.

**Decision:** Introduce `SCHEDULED` and `ENTRY_IN_PROGRESS` states. Use database-backed scheduler with polling.

**Consequences:**
- ✅ Runs can be created days in advance
- ✅ Entry/exit times are configurable per strategy
- ✅ Crash-safe: scheduler state persists in DB
- ✅ No external dependencies (Quartz, etc.)
- ⚠️ 30-second polling interval means ±30s trigger accuracy
- ⚠️ Additional complexity in RunOrchestrator

### ADR-006: Config Snapshot at Run Creation

**Context:** User can change strategy config after creating a run. Should the run use old or new config?

**Decision:** Freeze config as JSONB snapshot at run creation time. Run is immutable after creation.

**Consequences:**
- ✅ Run behavior is deterministic and auditable
- ✅ Config changes don't affect existing runs
- ✅ Can reconstruct exact run parameters from snapshot
- ⚠️ Config snapshot stored as JSONB (adds ~1KB per run)

### ADR-007: Strike Resolution at Entry Time

**Context:** Strikes must be resolved when entry scheduler fires, not at run creation.

**Decision:** Defer strike resolution to `handleEntryTrigger()`. Use spot price at entry time.

**Consequences:**
- ✅ Strikes are based on live market data
- ✅ ATM calculation is accurate
- ⚠️ If market data unavailable at entry time, entry fails
- ⚠️ Requires QuoteCache to be populated before entry

---

## Data Flow Summary

### Run Creation Flow
1. User submits `{ strategy: "PHASE_SPREAD" }`
2. `CreateRunUseCase` loads user's config
3. Creates config snapshot (frozen copy)
4. Creates `Run` in `SCHEDULED` state
5. Registers `ENTRY` and `EXIT` tasks in `scheduled_task` table
6. Returns `RunResponse` with `status: SCHEDULED`

### Entry Trigger Flow
1. `SchedulerPollerService` polls every 30s
2. Finds `scheduled_task` where `status=PENDING` and `trigger_time <= NOW()`
3. Marks task as `FIRED`
4. Publishes `ScheduledTaskFiredEvent(ENTRY)`
5. `RunOrchestrator.onScheduledTaskFired()` handles event
6. Transitions `SCHEDULED` → `ENTRY_IN_PROGRESS`
7. Resolves ATM strikes using current spot price
8. Creates `Leg` entities
9. Places entry orders via `BrokerClient`
10. Existing `OrderUpdateEvent` flow handles fills
11. Transitions `ENTRY_IN_PROGRESS` → `ACTIVE` when all filled

### Exit Trigger Flow
1. `SchedulerPollerService` finds `EXIT` task due
2. Publishes `ScheduledTaskFiredEvent(EXIT)`
3. `RunOrchestrator.handleExitTrigger()` handles event
4. Transitions `ACTIVE` → `SQUARING_OFF`
5. Places exit orders for all active legs
6. Existing flow handles fills
7. Transitions `SQUARING_OFF` → `COMPLETED` when all closed

---

## Risk Analysis

### High Risk
1. **Parameter ordering bug in CreateRunUseCase** (lines 104-113)
   - **Impact:** Runtime crash when creating scheduled runs
   - **Mitigation:** Fix immediately in Phase 1A

2. **Missing event handler in RunOrchestrator**
   - **Impact:** Scheduled tasks fire but nothing happens
   - **Mitigation:** Implement in Phase 1B with comprehensive logging

### Medium Risk
1. **Config serialization failures**
   - **Impact:** Cannot persist or load config snapshots
   - **Mitigation:** Add try-catch with fallback, comprehensive tests

2. **Strike resolution failures**
   - **Impact:** Entry cannot proceed if spot price unavailable
   - **Mitigation:** Add retry logic, transition to `RECOVERY_PENDING`

### Low Risk
1. **Frontend breaking changes**
   - **Impact:** Old clients send full parameters, new backend expects minimal
   - **Mitigation:** `CreateRunUseCase` already supports both formats (backward compatible)

---

## Success Criteria

Phase 1 is complete when:

1. ✅ Users can create runs with only `{ strategy: "PHASE_SPREAD" }`
2. ✅ Runs start in `SCHEDULED` state
3. ✅ Entry scheduler fires at configured time
4. ✅ Run transitions `SCHEDULED` → `ENTRY_IN_PROGRESS` → `ACTIVE`
5. ✅ Strikes are resolved at entry time based on live spot price
6. ✅ Exit scheduler fires at configured time
7. ✅ Run transitions `ACTIVE` → `SQUARING_OFF` → `COMPLETED`
8. ✅ Config snapshot is persisted and used throughout run lifecycle
9. ✅ All state transitions are audited
10. ✅ System is crash-safe (scheduler state persists in DB)

---

## Next Steps

After Phase 1 completion, consider:

- **Phase 2:** Advanced scheduling (recurring runs, cron expressions)
- **Phase 3:** Multi-leg strategies (iron condor, butterfly)
- **Phase 4:** Dynamic strike adjustment (delta-based, IV-based)
- **Phase 5:** Partial fills handling
- **Phase 6:** Order modification (limit → market conversion)

---

## References

- [ADR-001: Hexagonal Architecture](docs/adr/ADR-001-hexagonal-architecture.md)
- [ADR-002: Single Writer Run Orchestrator](docs/adr/ADR-002-single-writer-run-orchestrator.md)
- [ADR-003: No Broker Calls in Transactions](docs/adr/ADR-003-no-broker-calls-in-transactions.md)
- [ADR-004: PostgreSQL Flyway No H2](docs/adr/ADR-004-postgresql-flyway-no-h2.md)
