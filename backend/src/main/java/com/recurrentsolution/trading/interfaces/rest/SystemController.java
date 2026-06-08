package com.recurrentsolution.trading.interfaces.rest;

import com.recurrentsolution.trading.application.usecase.GetServerIpUseCase;
import com.recurrentsolution.trading.application.usecase.HealthService;
import com.recurrentsolution.trading.application.dto.ServerIpResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

/**
 * Application health and metadata endpoints.
 *
 * <h2>Why not just use Spring Actuator?</h2>
 * Spring Actuator {@code /actuator/health} covers infrastructure (DB, disk, etc.).
 * This controller exposes <em>application-level</em> status — "is the trading system
 * ready to accept runs?" — a business concept that Actuator cannot express:
 * <ul>
 *   <li>Is the Kite OAuth session valid?</li>
 *   <li>Is the Kite WebSocket tick feed connected?</li>
 *   <li>How many runs are live right now?</li>
 *   <li>What is JVM heap pressure?</li>
 * </ul>
 *
 * <h2>Endpoints</h2>
 * <ul>
 *   <li>{@code GET /v1/system/ping} — lightweight liveness probe (no DB hit)</li>
 *   <li>{@code GET /v1/system/health} — full application health report</li>
 * </ul>
 */
@RestController
@RequestMapping("/v1/system")
public class SystemController {

    private final HealthService healthService;
    private final GetServerIpUseCase getServerIpUseCase;

    public SystemController(HealthService healthService, GetServerIpUseCase getServerIpUseCase) {
        this.healthService = healthService;
        this.getServerIpUseCase = getServerIpUseCase;
    }

    /**
     * Lightweight liveness probe — returns immediately with no I/O.
     * Safe to call at high frequency by load balancers and k8s liveness probes.
     */
    @GetMapping("/ping")
    public ResponseEntity<Map<String, Object>> ping() {
        return ResponseEntity.ok(Map.of(
                "status",    "UP",
                "timestamp", Instant.now().toString(),
                "version",   "0.0.1-SNAPSHOT"
        ));
    }

    /**
     * Full application health report.
     *
     * <p>Checks: database connectivity, broker session validity, Kite WebSocket feed,
     * active run count, and JVM heap usage.</p>
     *
     * <p>HTTP response codes:</p>
     * <ul>
     *   <li>{@code 200 OK}       — overall status is {@code UP}</li>
     *   <li>{@code 207 MULTI_STATUS} — overall status is {@code DEGRADED}
     *       (DB is up but broker session is missing/expired)</li>
     *   <li>{@code 503 SERVICE_UNAVAILABLE} — overall status is {@code DOWN}
     *       (database unreachable)</li>
     * </ul>
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> report = healthService.health();
        String status = (String) report.get("status");

        HttpStatus httpStatus = switch (status) {
            case "UP"       -> HttpStatus.OK;
            case "DEGRADED" -> HttpStatus.MULTI_STATUS;
            default         -> HttpStatus.SERVICE_UNAVAILABLE;
        };

        return ResponseEntity.status(httpStatus).body(report);
    }

    /**
     * Public outbound IP of this server (for Zerodha Kite app IP whitelisting).
     */
    @GetMapping("/server-ip")
    public ServerIpResponse serverIp() {
        return getServerIpUseCase.execute();
    }
}
