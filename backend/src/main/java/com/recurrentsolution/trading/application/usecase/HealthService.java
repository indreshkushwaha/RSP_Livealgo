package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.port.BrokerSessionRepository;
import com.recurrentsolution.trading.application.port.KiteTickWebSocketPort;
import com.recurrentsolution.trading.domain.session.BrokerSession;
import com.recurrentsolution.trading.runtime.orchestrator.RunCache;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * HealthService — aggregates real-time health status of all application subsystems.
 *
 * <h2>Checks performed</h2>
 * <ul>
 *   <li><strong>database</strong> — executes a trivial SQL ping via JPA EntityManager;
 *       reports UP/DOWN and latency in milliseconds</li>
 *   <li><strong>brokerSession</strong> — queries the active Kite OAuth session;
 *       reports UP when a usable session exists, otherwise DOWN with a reason</li>
 *   <li><strong>marketFeed</strong> — checks whether the Kite WebSocket tick feed
 *       ({@code wss://ws.kite.trade}) is currently connected</li>
 *   <li><strong>activeRuns</strong> — counts live runs in the in-memory RunCache</li>
 *   <li><strong>jvm</strong> — reports heap usage as a percentage of max heap</li>
 * </ul>
 *
 * <h2>Overall status</h2>
 * The top-level {@code status} field is {@code UP} only if <em>all</em> critical
 * checks (database, brokerSession) are UP. Non-critical checks (marketFeed, jvm)
 * can be WARN without flipping the overall status to DOWN.
 *
 * <h2>Architecture note</h2>
 * Application layer — depends only on ports (interfaces) and the runtime
 * {@link RunCache}. Never imports infrastructure adapters directly.
 */
@Service
public class HealthService {

    private static final Logger log = LoggerFactory.getLogger(HealthService.class);

    private static final String UP   = "UP";
    private static final String DOWN = "DOWN";
    private static final String WARN = "WARN";

    /** JVM heap usage threshold above which the jvm check is reported as WARN. */
    private static final double HEAP_WARN_THRESHOLD = 0.85;

    private final EntityManager           entityManager;
    private final BrokerSessionRepository sessionRepository;
    private final KiteTickWebSocketPort   webSocketPort;
    private final RunCache                runCache;

    public HealthService(
            EntityManager entityManager,
            BrokerSessionRepository sessionRepository,
            KiteTickWebSocketPort webSocketPort,
            RunCache runCache) {
        this.entityManager     = entityManager;
        this.sessionRepository = sessionRepository;
        this.webSocketPort     = webSocketPort;
        this.runCache          = runCache;
    }

    // ── Public API ────────────────────────────────────────────────────────

    /**
     * Build and return a full health report.
     *
     * @return ordered map suitable for direct JSON serialisation
     */
    public Map<String, Object> health() {
        Map<String, Object> checks = new LinkedHashMap<>();

        Map<String, Object> db          = checkDatabase();
        Map<String, Object> session     = checkBrokerSession();
        Map<String, Object> marketFeed  = checkMarketFeed();
        Map<String, Object> jvm         = checkJvm();
        Map<String, Object> activeRuns  = checkActiveRuns();

        checks.put("database",      db);
        checks.put("brokerSession", session);
        checks.put("marketFeed",    marketFeed);
        checks.put("activeRuns",    activeRuns);
        checks.put("jvm",           jvm);

        String overall = deriveOverall(db, session);

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("status",    overall);
        report.put("timestamp", Instant.now().toString());
        report.put("version",   "0.0.1-SNAPSHOT");
        report.put("checks",    checks);
        return report;
    }

    // ── Individual checks ─────────────────────────────────────────────────

    /**
     * Ping the database with a SELECT 1 and measure round-trip latency.
     */
    private Map<String, Object> checkDatabase() {
        Map<String, Object> result = new LinkedHashMap<>();
        long start = System.currentTimeMillis();
        try {
            entityManager.createNativeQuery("SELECT 1").getSingleResult();
            long latencyMs = System.currentTimeMillis() - start;
            result.put("status",    UP);
            result.put("latencyMs", latencyMs);
        } catch (Exception e) {
            log.warn("HealthService: database check failed — {}", e.getMessage());
            result.put("status", DOWN);
            result.put("error",  e.getMessage());
        }
        return result;
    }

    /**
     * Check for an active, non-expired Kite OAuth session.
     */
    private Map<String, Object> checkBrokerSession() {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            Optional<BrokerSession> sessionOpt = sessionRepository.findActiveSession();
            if (sessionOpt.isEmpty()) {
                result.put("status", DOWN);
                result.put("reason", "No active broker session — login required");
            } else {
                BrokerSession session = sessionOpt.get();
                if (!session.isUsable()) {
                    result.put("status",  DOWN);
                    result.put("reason",  "Session exists but is not usable (expired or inactive)");
                    result.put("expiry",  session.tokenExpiry().toString());
                } else {
                    result.put("status",     UP);
                    result.put("broker",     session.brokerName().name());
                    result.put("userId",     session.brokerUserId());
                    result.put("username",   session.brokerUsername());
                    result.put("expiresAt",  session.tokenExpiry().toString());
                }
            }
        } catch (Exception e) {
            log.warn("HealthService: broker session check failed — {}", e.getMessage());
            result.put("status", DOWN);
            result.put("error",  e.getMessage());
        }
        return result;
    }

    /**
     * Report whether the Kite WebSocket tick feed is connected.
     */
    private Map<String, Object> checkMarketFeed() {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            boolean connected = webSocketPort.isConnected();
            result.put("status",    connected ? UP : DOWN);
            result.put("connected", connected);
        } catch (Exception e) {
            log.warn("HealthService: market feed check failed — {}", e.getMessage());
            result.put("status", DOWN);
            result.put("error",  e.getMessage());
        }
        return result;
    }

    /**
     * Report the number of active runs from the in-memory RunCache.
     */
    private Map<String, Object> checkActiveRuns() {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            int count = runCache.size();
            result.put("status", UP);
            result.put("count",  count);
        } catch (Exception e) {
            log.warn("HealthService: active runs check failed — {}", e.getMessage());
            result.put("status", WARN);
            result.put("error",  e.getMessage());
        }
        return result;
    }

    /**
     * Report JVM heap utilisation.
     */
    private Map<String, Object> checkJvm() {
        Map<String, Object> result = new LinkedHashMap<>();
        Runtime rt = Runtime.getRuntime();
        long maxHeap  = rt.maxMemory();
        long usedHeap = rt.totalMemory() - rt.freeMemory();
        double usedPct = maxHeap > 0 ? (double) usedHeap / maxHeap : 0.0;

        String status = usedPct >= HEAP_WARN_THRESHOLD ? WARN : UP;
        result.put("status",         status);
        result.put("heapUsedMb",     usedHeap  / (1024 * 1024));
        result.put("heapMaxMb",      maxHeap   / (1024 * 1024));
        result.put("heapUsedPct",    Math.round(usedPct * 1000.0) / 10.0);
        result.put("processors",     rt.availableProcessors());
        return result;
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    /**
     * Overall status is UP only when both critical checks (database, brokerSession) are UP.
     * If either is DOWN the overall status is DOWN.
     */
    private String deriveOverall(Map<String, Object> db, Map<String, Object> session) {
        if (DOWN.equals(db.get("status"))) return DOWN;
        if (DOWN.equals(session.get("status"))) return "DEGRADED";
        return UP;
    }
}
