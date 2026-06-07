package com.recurrentsolution.trading.interfaces.rest;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

/**
 * Application health and metadata endpoint.
 *
 * <h2>Why not just use Spring Actuator?</h2>
 * Spring Actuator /actuator/health provides infrastructure health (DB, etc.).
 * This endpoint provides application-level status — "is the trading system
 * ready to accept runs?" — which is a business concept, not an infra concept.
 *
 * In later phases this will report:
 *   - Broker connection status
 *   - Market data feed status
 *   - Number of active runs
 *   - Last reconciliation timestamp
 */
@RestController
@RequestMapping("/v1/system")
public class SystemController {

    @GetMapping("/ping")
    public ResponseEntity<Map<String, Object>> ping() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "timestamp", Instant.now().toString(),
                "version", "0.0.1-SNAPSHOT"
        ));
    }
}
