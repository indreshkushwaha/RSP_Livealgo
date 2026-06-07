/**
 * Domain layer — the heart of the trading platform.
 *
 * <h2>Architectural Contract</h2>
 * <ul>
 *   <li>ZERO dependencies on Spring, JPA, Hibernate, or any broker SDK.</li>
 *   <li>ZERO dependencies on any other layer in this project.</li>
 *   <li>Only java.*, java.math.*, java.time.*, java.util.* allowed.</li>
 * </ul>
 *
 * <h2>Contents</h2>
 * <ul>
 *   <li>{@code domain.run}          — Run aggregate root, RunState, RunStatus</li>
 *   <li>{@code domain.leg}          — Leg entity, LegStatus, OptionType</li>
 *   <li>{@code domain.order}        — BrokerOrder entity, BrokerOrderStatus</li>
 *   <li>{@code domain.strategy}     — Strategy interfaces and StrategyAction hierarchy</li>
 *   <li>{@code domain.reconciliation} — Reconciliation result types</li>
 *   <li>{@code domain.common}       — Shared value objects: Money, Quote, Instrument</li>
 * </ul>
 *
 * <h2>Why framework-free?</h2>
 * Domain logic must be testable with plain JUnit — no Spring context, no database,
 * no broker connection. This makes unit tests run in milliseconds and forces
 * business rules to be expressed as pure Java, not framework annotations.
 */
package com.recurrentsolution.trading.domain;
