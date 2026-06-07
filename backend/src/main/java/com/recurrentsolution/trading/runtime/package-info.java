/**
 * Runtime layer — live in-memory actors that process market data.
 *
 * <h2>Architectural Contract</h2>
 * <ul>
 *   <li>May import: {@code domain.*}, {@code application.port.*}</li>
 *   <li>Must NOT import: {@code infrastructure.*}, {@code interfaces.*}</li>
 *   <li>Spring annotations (@Component, @Service) are permitted here.</li>
 * </ul>
 *
 * <h2>Contents</h2>
 * <ul>
 *   <li>{@code runtime.orchestrator} — RunOrchestrator: single-writer actor per Run</li>
 *   <li>{@code runtime.registry}     — RunRegistry, TokenSubscriptionRegistry</li>
 *   <li>{@code runtime.market}       — QuoteCache, TickDispatcher, TickReceiver</li>
 *   <li>{@code runtime.scheduler}    — Reconciliation and snapshot schedulers</li>
 *   <li>{@code runtime.snapshot}     — Snapshot builders (RunSnapshot, DashboardSnapshot)</li>
 *   <li>{@code runtime.event}        — Internal application events</li>
 * </ul>
 *
 * <h2>Single Writer Principle</h2>
 * Each {@code RunOrchestrator} is the ONLY writer for its Run's state.
 * No other class in any layer may mutate Run, Leg, or BrokerOrder state.
 * This eliminates the need for distributed locking and makes concurrency
 * reasoning local to one class.
 */
package com.recurrentsolution.trading.runtime;
