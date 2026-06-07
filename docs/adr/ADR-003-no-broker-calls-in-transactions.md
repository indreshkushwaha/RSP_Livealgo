# ADR-003: No Broker Calls Inside @Transactional

**Status:** Accepted  
**Date:** 2026-06-07

---

## Context

We use JPA with Spring's `@Transactional`. Broker API calls are HTTP calls to Zerodha Kite.

## Problem

If a broker call is made inside a `@Transactional` method:
1. The DB transaction holds a connection while waiting for Kite HTTP response
2. Kite calls can take 200ms–2s (network latency, exchange latency)
3. Under load, this exhausts the HikariCP connection pool
4. If the transaction fails after the broker call succeeds → inconsistent state

## Decision

**Rule:** Broker calls are NEVER inside `@Transactional` methods.

### Correct Pattern

```java
// 1. Execute broker call (outside transaction)
BrokerOrderResult result = brokerClient.placeOrder(orderRequest);

// 2. Only if broker succeeds, persist state (in new transaction)
if (result.isSuccess()) {
    orderRepository.save(buildOrder(result));
    runRepository.save(updatedRun);
}
```

### Incorrect Pattern (forbidden)

```java
@Transactional  // ← WRONG: holds DB connection during broker HTTP call
public void placeOrder(...) {
    brokerClient.placeOrder(...);  // ← takes 500ms, holding connection
    orderRepository.save(...);
}
```

## Consequences

- ✅ Connection pool never exhausted by slow broker calls
- ✅ State consistency — database only updated on confirmed broker response
- ✅ Reconciliation is the safety net if the app crashes between broker call and persist
- ⚠️ More explicit error handling required in execution module
