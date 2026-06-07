# ADR-002: Single Writer Principle for RunOrchestrator

**Status:** Accepted  
**Date:** 2026-06-07

---

## Context

The platform receives market ticks at very high frequency (100-500ms intervals).
Multiple ticks may arrive concurrently for different instruments.
Each `Run` has legs, orders, and state that must remain consistent.

## Decision

Every `Run` is owned by exactly one `RunOrchestrator` instance.
Only that orchestrator may mutate the run's state, legs, and orders.

```
Tick → TickDispatcher → RunOrchestrator (single thread per run)
                          ↕
                       RunState, Legs, Orders
```

**No other class may call mutating methods on Run, RunState, Leg, or Order.**

### Evaluation Coalescing

Because ticks arrive faster than evaluations complete:

```
AtomicBoolean evalInProgress
volatile boolean pendingEvaluation

onTick():
  if evalInProgress.compareAndSet(false, true):
    evaluate()
  else:
    pendingEvaluation = true

afterEval():
  if pendingEvaluation:
    pendingEvaluation = false
    evaluate()
  else:
    evalInProgress.set(false)
```

This means: we never evaluate stale ticks, and we never queue unbounded work.

## Consequences

- ✅ No synchronized blocks needed in strategy evaluation
- ✅ Consistent state — no partial mutations from concurrent ticks  
- ✅ Predictable performance — bounded work per tick
- ⚠️ RunOrchestrator becomes a stateful actor — must be carefully lifecycle-managed
