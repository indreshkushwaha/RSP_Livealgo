/**
 * Interfaces layer — HTTP and WebSocket entry points.
 *
 * <h2>Architectural Contract</h2>
 * <ul>
 *   <li>May import: {@code application.usecase.*}, {@code application.dto.*}</li>
 *   <li>Must NOT import: {@code domain.*} directly (use DTOs)</li>
 *   <li>Must NOT import: {@code infrastructure.*}, {@code runtime.*}</li>
 *   <li>Spring MVC, Spring WebSocket annotations belong here — ONLY here.</li>
 * </ul>
 *
 * <h2>Contents</h2>
 * <ul>
 *   <li>{@code interfaces.rest}      — REST controllers (@RestController)</li>
 *   <li>{@code interfaces.websocket} — WebSocket message handlers</li>
 *   <li>{@code interfaces.mapper}    — MapStruct mappers (domain ↔ DTO)</li>
 * </ul>
 *
 * <h2>Why DTOs instead of domain objects?</h2>
 * REST responses must be stable — clients depend on the JSON shape.
 * Domain objects change as business rules evolve. DTOs are the stable
 * contract between the backend and the frontend.
 */
package com.recurrentsolution.trading.interfaces;
