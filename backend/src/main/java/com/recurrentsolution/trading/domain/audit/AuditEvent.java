package com.recurrentsolution.trading.domain.audit;

import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.order.BrokerOrderStatus;
import com.recurrentsolution.trading.domain.run.RunStatus;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * AuditEvent — an immutable, append-only record of a meaningful system event.
 *
 * <h2>What gets logged here</h2>
 * <ul>
 *   <li>Strategy evaluated and recommended an action</li>
 *   <li>Broker order placed / filled / rejected</li>
 *   <li>Run status transitioned (complementing {@code run_state})</li>
 *   <li>Max loss limit breached</li>
 *   <li>Manual square-off initiated</li>
 *   <li>Recovery attempt started / ended</li>
 *   <li>WebSocket connection events</li>
 *   <li>Reconciliation events</li>
 * </ul>
 *
 * <h2>Why both AuditEvent and RunState?</h2>
 * {@code RunState} is a structured state machine trace — it records exactly
 * what transitions occurred, with P&L snapshots. It is queryable by transition type.
 * {@code AuditEvent} is an unstructured narrative — it records <em>why</em>
 * things happened. The two are complementary.
 *
 * <h2>Immutability</h2>
 * AuditEvent is a record. The {@code audit_event} table is append-only.
 * There is no {@code update} or {@code delete} method on {@link com.recurrentsolution.trading.application.port.AuditEventRepository}.
 *
 * <h2>event_data format</h2>
 * {@code eventData} is a JSON string. Using {@code String} (not a structured type)
 * keeps the domain layer framework-free. The serialisation happens in the infrastructure layer.
 *
 * <h2>Architecture note</h2>
 * Pure Java domain object — ZERO Spring/JPA annotations.
 */
public record AuditEvent(
        UUID    id,
        UUID    runId,       // null for system-level events
        String  eventType,   // SCREAMING_SNAKE_CASE, e.g. "ORDER_PLACED"
        String  severity,    // "DEBUG" | "INFO" | "WARN" | "ERROR" | "CRITICAL"
        String  message,     // short human-readable summary (≤500 chars)
        String  eventData,   // JSON payload (null if no extra context)
        String  source,      // which component emitted this
        Instant occurredAt
) {
    public AuditEvent {
        Objects.requireNonNull(id,         "id must not be null");
        Objects.requireNonNull(eventType,  "eventType must not be null");
        Objects.requireNonNull(severity,   "severity must not be null");
        Objects.requireNonNull(message,    "message must not be null");
        Objects.requireNonNull(source,     "source must not be null");
        Objects.requireNonNull(occurredAt, "occurredAt must not be null");
        if (message.length() > 500) throw new IllegalArgumentException(
            "AuditEvent message must be ≤ 500 chars, got: " + message.length());
    }

    // ── Factory methods — one per logical event category ──────────────────

    /** A new Run was created and queued for entry. */
    public static AuditEvent runCreated(UUID runId, String strategyName, String createdBy) {
        return info(runId,
            "RUN_CREATED",
            "Run created: strategy=" + strategyName + " by=" + createdBy,
            "{\"strategyName\":\"" + strategyName + "\",\"createdBy\":\"" + createdBy + "\"}",
            "CreateRunUseCase"
        );
    }

    /** A Run's status transitioned from one state to another. */
    public static AuditEvent statusChanged(
            UUID runId,
            RunStatus from,
            RunStatus to,
            String triggerSource,
            String reason) {
        return info(runId,
            "STATUS_CHANGED",
            "Run status: " + from + " → " + to + " [" + triggerSource + "]",
            "{\"from\":\"" + from + "\",\"to\":\"" + to
                + "\",\"trigger\":\"" + triggerSource + "\",\"reason\":\"" + reason + "\"}",
            triggerSource
        );
    }

    /** The strategy evaluated and returned an action. */
    public static AuditEvent strategyEvaluated(UUID runId, String actionType, String source) {
        return debug(runId,
            "STRATEGY_EVALUATED",
            "Strategy evaluated: action=" + actionType,
            "{\"action\":\"" + actionType + "\"}",
            source
        );
    }

    /** A broker order was placed (Kite API called successfully). */
    public static AuditEvent orderPlaced(
            UUID runId,
            UUID legId,
            String brokerOrderId,
            String tradingSymbol,
            String transactionType,
            int quantity) {
        return info(runId,
            "ORDER_PLACED",
            "Order placed: " + transactionType + " " + quantity + "× " + tradingSymbol
                + " brokerOrderId=" + brokerOrderId,
            "{\"legId\":\"" + legId + "\",\"brokerOrderId\":\"" + brokerOrderId
                + "\",\"symbol\":\"" + tradingSymbol + "\",\"side\":\"" + transactionType
                + "\",\"qty\":" + quantity + "}",
            "RunOrchestrator"
        );
    }

    /** A broker order was fully filled. */
    public static AuditEvent orderFilled(
            UUID runId,
            String brokerOrderId,
            String tradingSymbol,
            int quantity,
            Money averagePrice) {
        return info(runId,
            "ORDER_FILLED",
            "Order filled: " + quantity + "× " + tradingSymbol
                + " @ " + averagePrice + " brokerOrderId=" + brokerOrderId,
            "{\"brokerOrderId\":\"" + brokerOrderId + "\",\"symbol\":\"" + tradingSymbol
                + "\",\"qty\":" + quantity + ",\"avgPrice\":\"" + averagePrice.amount().toPlainString() + "\"}",
            "OrderCallbackHandler"
        );
    }

    /** A broker order was rejected by the exchange or Kite. */
    public static AuditEvent orderRejected(
            UUID runId,
            String brokerOrderId,
            String tradingSymbol,
            String reason) {
        return event(runId,
            "ORDER_REJECTED", "ERROR",
            "Order rejected: " + tradingSymbol + " reason=" + reason
                + " brokerOrderId=" + brokerOrderId,
            "{\"brokerOrderId\":\"" + brokerOrderId + "\",\"symbol\":\"" + tradingSymbol
                + "\",\"reason\":\"" + reason + "\"}",
            "OrderCallbackHandler"
        );
    }

    /** The max loss limit was breached — square-off will be triggered. */
    public static AuditEvent maxLossBreached(UUID runId, Money currentPnl, Money limit) {
        return event(runId,
            "MAX_LOSS_BREACHED", "WARN",
            "Max loss breached: pnl=" + currentPnl + " limit=" + limit.negate(),
            "{\"currentPnl\":\"" + currentPnl.amount().toPlainString()
                + "\",\"limit\":\"" + limit.amount().toPlainString() + "\"}",
            "RunOrchestrator"
        );
    }

    /** A manual square-off was initiated by a user. */
    public static AuditEvent manualSquareOffInitiated(UUID runId, String initiatedBy) {
        return event(runId,
            "MANUAL_SQUAREOFF_INITIATED", "WARN",
            "Manual square-off initiated by: " + initiatedBy,
            "{\"initiatedBy\":\"" + initiatedBy + "\"}",
            "SquareOffRunUseCase"
        );
    }

    /** User chose a recovery action from the UI while the run is in a failure state. */
    public static AuditEvent manualRecoveryInitiated(
            UUID runId, String action, String initiatedBy, String reason) {
        return event(runId,
            "MANUAL_RECOVERY_INITIATED", "WARN",
            "Manual recovery [" + action + "] by: " + initiatedBy + " — " + reason,
            "{\"action\":\"" + action + "\",\"initiatedBy\":\"" + initiatedBy
                    + "\",\"reason\":\"" + reason + "\"}",
            "RecoverRunUseCase"
        );
    }

    /** Scheduled entry could not place orders (strike selection, chain, session, etc.). */
    public static AuditEvent scheduledEntryFailed(UUID runId, String message) {
        String summary = message.length() > 500 ? message.substring(0, 497) + "..." : message;
        String escaped = message.replace("\\", "\\\\").replace("\"", "\\\"");
        return event(runId,
                "SCHEDULED_ENTRY_FAILED", "ERROR",
                summary,
                "{\"message\":\"" + escaped + "\"}",
                "RunOrchestrator"
        );
    }

    /** A manual force-complete was initiated by a user. */
    public static AuditEvent manualForceCompleteInitiated(UUID runId, String initiatedBy, String reason) {
        return event(runId,
            "MANUAL_FORCE_COMPLETE_INITIATED", "WARN",
            "Manual force-complete by: " + initiatedBy + " — " + reason,
            "{\"initiatedBy\":\"" + initiatedBy + "\",\"reason\":\"" + reason + "\"}",
            "ForceCompleteRunUseCase"
        );
    }

    /** A recovery attempt was started. */
    public static AuditEvent recoveryStarted(UUID runId, int attemptNumber, String reason) {
        return event(runId,
            "RECOVERY_STARTED", "WARN",
            "Recovery attempt #" + attemptNumber + " started: " + reason,
            "{\"attempt\":" + attemptNumber + ",\"reason\":\"" + reason + "\"}",
            "RecoveryExecutor"
        );
    }

    /** The Kite WebSocket connection status changed. */
    public static AuditEvent webSocketEvent(String message, String details) {
        return event(null,
            "WEBSOCKET_EVENT", "INFO",
            message,
            details,
            "KiteWebSocketAdapter"
        );
    }

    /** The reconciliation job found and handled a discrepancy. */
    public static AuditEvent reconciliationEvent(UUID runId, String message, String severity, String details) {
        return event(runId,
            "RECONCILIATION_EVENT", severity,
            message,
            details,
            "ReconciliationJob"
        );
    }

    public static AuditEvent reconciliationMatched(UUID runId, String trigger) {
        return event(runId,
            "RECONCILIATION_MATCHED", "INFO",
            "Reconciliation matched for trigger: " + trigger,
            "{\"trigger\":\"" + trigger + "\"}",
            "ReconciliationService"
        );
    }

    public static AuditEvent reconciliationMismatch(UUID runId, String trigger, int mismatchCount) {
        return event(runId,
            "RECONCILIATION_MISMATCH", "WARN",
            "Reconciliation found " + mismatchCount + " mismatch(es) for trigger: " + trigger,
            "{\"trigger\":\"" + trigger + "\",\"mismatchCount\":" + mismatchCount + "}",
            "ReconciliationService"
        );
    }

    public static AuditEvent recoveryStepExecuted(UUID runId, String stepType, String description) {
        return event(runId,
            "RECOVERY_STEP_EXECUTED", "INFO",
            "Recovery step " + stepType + ": " + description,
            "{\"stepType\":\"" + stepType + "\"}",
            "RunOrchestrator"
        );
    }

    // ── Internal builder helpers ──────────────────────────────────────────

    private static AuditEvent debug(UUID runId, String type, String msg, String data, String src) {
        return event(runId, type, "DEBUG", msg, data, src);
    }

    private static AuditEvent info(UUID runId, String type, String msg, String data, String src) {
        return event(runId, type, "INFO", msg, data, src);
    }

    private static AuditEvent event(
            UUID runId, String type, String severity, String msg, String data, String src) {
        return new AuditEvent(UUID.randomUUID(), runId, type, severity, msg, data, src, Instant.now());
    }
}
