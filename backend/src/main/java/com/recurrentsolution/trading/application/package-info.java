/**
 * Application layer — orchestrates domain logic and defines ports.
 *
 * <h2>Architectural Contract</h2>
 * <ul>
 *   <li>May import: {@code domain.*}</li>
 *   <li>Must NOT import: {@code infrastructure.*}, {@code runtime.*}, {@code interfaces.*}</li>
 *   <li>Spring annotations (@Service, @Transactional) are permitted here.</li>
 * </ul>
 *
 * <h2>Contents</h2>
 * <ul>
 *   <li>{@code application.port}    — Interfaces (ports) that infrastructure must implement</li>
 *   <li>{@code application.usecase} — One class per user action (CreateRun, SquareOffRun, etc.)</li>
 *   <li>{@code application.service} — Domain services shared across use cases</li>
 *   <li>{@code application.dto}     — Request/response objects crossing the layer boundary</li>
 * </ul>
 *
 * <h2>The Port Pattern</h2>
 * The application layer defines interfaces (ports) for everything it needs from the outside world:
 * {@code RunRepository}, {@code BrokerClient}, {@code AuditEventRepository}, etc.
 * The infrastructure layer provides the concrete implementations (adapters).
 * The application layer never imports the adapter — only the port interface.
 */
package com.recurrentsolution.trading.application;
