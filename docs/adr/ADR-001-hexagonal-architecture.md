# ADR-001: Hexagonal Architecture

**Status:** Accepted  
**Date:** 2026-06-07  
**Deciders:** Architecture Board

---

## Context

We are building a trading platform that must:
1. Remain testable in isolation (domain logic without Spring, without broker SDKs)
2. Support multiple broker adapters in the future (Zerodha today, others tomorrow)
3. Allow infrastructure to be swapped (PostgreSQL today, Aurora tomorrow)
4. Survive complex concurrency requirements without coupling business rules to threading

## Decision

We adopt **Hexagonal Architecture** (Ports & Adapters) as the structural pattern.

### Layer Definitions

| Layer | Responsibility | Allowed Dependencies |
|-------|---------------|---------------------|
| `domain` | Business rules, aggregates, value objects | Nothing (pure Java) |
| `application` | Use cases, orchestration, port interfaces | `domain` only |
| `infrastructure` | DB adapters, broker clients, schedulers | `application` ports |
| `interfaces` | REST controllers, WebSocket handlers | `application` use cases |
| `runtime` | Live actor model (RunOrchestrator) | `domain` + `application` ports |
| `shared` | Cross-cutting utilities | Nothing Spring-specific |
| `bootstrap` | Spring wiring, main class | Everything |

### Dependency Rule (strictly enforced)

```
interfaces   → application → domain
infrastructure → application ports
runtime      → domain + application ports
bootstrap    → wires everything
```

Domain **never** imports Spring, JPA, or broker SDKs.

## Consequences

- ✅ Domain is 100% unit-testable with no Spring context
- ✅ Broker SDK changes don't touch domain or application
- ✅ Infrastructure can be replaced independently
- ⚠️ More files than a simple layered architecture — accepted trade-off for maintainability
