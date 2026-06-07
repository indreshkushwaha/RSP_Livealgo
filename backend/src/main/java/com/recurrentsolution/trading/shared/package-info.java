/**
 * Shared utilities — cross-cutting concerns with no layer dependencies.
 *
 * <h2>Architectural Contract</h2>
 * <ul>
 *   <li>May be imported by ANY layer.</li>
 *   <li>Must NOT import from ANY project layer (domain, application, etc.).</li>
 *   <li>No Spring annotations. Pure Java utilities only.</li>
 * </ul>
 *
 * <h2>Contents</h2>
 * <ul>
 *   <li>Exception hierarchy ({@code TradingException} and subtypes)</li>
 *   <li>Clock abstraction (for testable time-dependent logic)</li>
 *   <li>General-purpose utility methods</li>
 * </ul>
 */
package com.recurrentsolution.trading.shared;
