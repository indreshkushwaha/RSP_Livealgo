/**
 * Infrastructure layer — adapters that implement application ports.
 *
 * <h2>Architectural Contract</h2>
 * <ul>
 *   <li>Implements interfaces defined in {@code application.port.*}</li>
 *   <li>May import: {@code domain.*}, {@code application.port.*}</li>
 *   <li>Must NOT import: {@code interfaces.*}, {@code runtime.*}</li>
 *   <li>All Spring, JPA, Flyway, and broker SDK imports belong here — ONLY here.</li>
 * </ul>
 *
 * <h2>Contents</h2>
 * <ul>
 *   <li>{@code infrastructure.persistence} — JPA entities, Spring Data repositories</li>
 *   <li>{@code infrastructure.broker}      — Zerodha Kite client adapter</li>
 *   <li>{@code infrastructure.websocket}   — Kite WebSocket tick receiver</li>
 *   <li>{@code infrastructure.scheduler}   — Spring @Scheduled jobs</li>
 *   <li>{@code infrastructure.config}      — Spring @Configuration beans</li>
 * </ul>
 *
 * <h2>The Adapter Pattern</h2>
 * Every class here implements a port interface from the application layer.
 * Example: {@code JpaRunRepository} implements {@code RunRepository} (the port).
 * The rest of the system only knows about the port — never the JPA adapter directly.
 */
package com.recurrentsolution.trading.infrastructure;
