/**
 * Bootstrap layer — Spring application wiring only.
 *
 * <h2>Architectural Contract</h2>
 * <ul>
 *   <li>The ONLY layer that may import everything (domain, application, infrastructure, etc.)</li>
 *   <li>Contains only: the main class and any top-level Spring wiring not belonging elsewhere.</li>
 *   <li>No business logic. No port implementations.</li>
 * </ul>
 *
 * <h2>Why a separate bootstrap package?</h2>
 * {@code @SpringBootApplication} triggers component scanning from its package downward.
 * Placing it at the root of the package tree would accidentally scan third-party
 * libraries on the classpath. Placing it in {@code bootstrap} and explicitly specifying
 * {@code scanBasePackages} gives us full control over what Spring sees.
 */
package com.recurrentsolution.trading.bootstrap;
