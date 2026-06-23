package com.recurrentsolution.trading.interfaces.rest;

import com.recurrentsolution.trading.application.dto.AuditEventResponse;
import com.recurrentsolution.trading.application.dto.BrokerOrderResponse;
import com.recurrentsolution.trading.application.dto.CreateRunRequest;
import com.recurrentsolution.trading.application.dto.LegResponse;
import com.recurrentsolution.trading.application.dto.OptionPairResponse;
import com.recurrentsolution.trading.application.dto.RunResponse;
import com.recurrentsolution.trading.application.dto.ForceCompleteRunRequest;
import com.recurrentsolution.trading.application.dto.ReconciliationStatusResponse;
import com.recurrentsolution.trading.application.dto.RecoverRunRequest;
import com.recurrentsolution.trading.application.dto.SquareOffRunRequest;
import com.recurrentsolution.trading.application.usecase.CreateRunUseCase;
import com.recurrentsolution.trading.application.usecase.ForceCompleteRunUseCase;
import com.recurrentsolution.trading.application.usecase.RecoverRunUseCase;
import com.recurrentsolution.trading.application.usecase.RunQueryService;
import com.recurrentsolution.trading.application.usecase.SquareOffRunUseCase;
import com.recurrentsolution.trading.infrastructure.security.AuthenticatedUserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * RunController — REST interface for all run lifecycle operations.
 *
 * <h2>URL prefix</h2>
 * All routes are under {@code /v1/runs} (the {@code /api} context path is added
 * by the server configuration in {@code application.yml}).
 * Full URL example: {@code POST http://localhost:8080/api/v1/runs}
 *
 * <h2>Authentication</h2>
 * User identity comes from the JWT in {@code Authorization: Bearer} header.
 *
 * <h2>Layer rule: controllers are thin</h2>
 * Controllers must NOT contain business logic. Every method body is one line:
 * delegate to the use case or query service. All decisions live in the application layer.
 */
@RestController
@RequestMapping("/v1/runs")
public class RunController {

    private final CreateRunUseCase        createRunUseCase;
    private final SquareOffRunUseCase     squareOffRunUseCase;
    private final ForceCompleteRunUseCase forceCompleteRunUseCase;
    private final RecoverRunUseCase       recoverRunUseCase;
    private final RunQueryService         runQueryService;

    public RunController(
            CreateRunUseCase createRunUseCase,
            SquareOffRunUseCase squareOffRunUseCase,
            ForceCompleteRunUseCase forceCompleteRunUseCase,
            RecoverRunUseCase recoverRunUseCase,
            RunQueryService runQueryService) {
        this.createRunUseCase        = createRunUseCase;
        this.squareOffRunUseCase     = squareOffRunUseCase;
        this.forceCompleteRunUseCase = forceCompleteRunUseCase;
        this.recoverRunUseCase       = recoverRunUseCase;
        this.runQueryService         = runQueryService;
    }

    /**
     * Create a new run in AWAITING_ENTRY state.
     *
     * <p>Responds 201 Created with the created run. The location header is NOT set
     * here — it will be added in Phase 22 when proper content negotiation is configured.</p>
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RunResponse createRun(@RequestBody CreateRunRequest request) {
        return createRunUseCase.execute(request, AuthenticatedUserPrincipal.requireUserId());
    }

    /**
     * List all runs, most recent first — wrapped in a PageResponse envelope
     * so the frontend can use consistent pagination handling.
     */
    @GetMapping
    public Map<String, Object> listRuns(
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "50") int size) {
        List<RunResponse> all = runQueryService.findAllRuns();
        int total = all.size();
        int from  = Math.min(page * size, total);
        int to    = Math.min(from + size, total);
        List<RunResponse> content = all.subList(from, to);
        return Map.of(
            "content",       content,
            "totalElements", total,
            "totalPages",    size == 0 ? 1 : (int) Math.ceil((double) total / size),
            "size",          size,
            "number",        page
        );
    }

    /**
     * Get the full details of a single run.
     * Used by the RunDetailPage header and P&L section.
     */
    @GetMapping("/{id}")
    public RunResponse getRun(@PathVariable UUID id) {
        return runQueryService.findRunById(id);
    }

    /**
     * Manually initiate a square-off for an active run.
     *
     * <p>This endpoint records the intent and fires an internal event.
     * The actual broker orders are placed asynchronously by the RunOrchestrator
     * when it receives the {@code SquareOffRequestedEvent}.
     * The response reflects the run state BEFORE the square-off completes.</p>
     */
    @PostMapping("/{id}/square-off")
    public RunResponse squareOff(
            @PathVariable UUID id,
            @RequestBody SquareOffRunRequest request) {
        return squareOffRunUseCase.execute(id, request);
    }

    /**
     * Administratively mark a run as COMPLETED from any non-terminal state.
     * Does not place broker exit orders — runtime cleanup is handled asynchronously.
     */
    @PostMapping("/{id}/force-complete")
    public RunResponse forceComplete(
            @PathVariable UUID id,
            @RequestBody ForceCompleteRunRequest request) {
        return forceCompleteRunUseCase.execute(id, request);
    }

    /** Last reconciliation compare result for recovery UI. */
    @GetMapping("/{id}/reconciliation")
    public ReconciliationStatusResponse getReconciliationStatus(@PathVariable UUID id) {
        return runQueryService.findReconciliationStatus(id);
    }

    /** User-initiated recovery: sync missing, square off, or force complete. */
    @PostMapping("/{id}/recover")
    public RunResponse recover(
            @PathVariable UUID id,
            @RequestBody RecoverRunRequest request) {
        return recoverRunUseCase.execute(id, request);
    }

    /**
     * List all legs for a run, ordered by leg number.
     * Used by the RunDetailPage legs section.
     */
    @GetMapping("/{id}/legs")
    public List<LegResponse> getLegs(@PathVariable UUID id) {
        return runQueryService.findLegsByRunId(id);
    }

    /**
     * List the phase-spread option pairs (CE/PE) for a run, with phase and status.
     * Used by the RunDetailPage Phase &amp; Adjustments section. Empty for legacy strategies.
     */
    @GetMapping("/{id}/pairs")
    public List<OptionPairResponse> getPairs(@PathVariable UUID id) {
        return runQueryService.findPairsByRunId(id);
    }

    /**
     * List all broker orders for a run, ordered by creation time.
     * Used by the RunDetailPage orders table.
     */
    @GetMapping("/{id}/orders")
    public List<BrokerOrderResponse> getOrders(@PathVariable UUID id) {
        return runQueryService.findOrdersByRunId(id);
    }

    /**
     * List the full audit trail for a run, ordered chronologically.
     * Used by the RunDetailPage audit timeline.
     */
    @GetMapping("/{id}/audit")
    public List<AuditEventResponse> getAuditEvents(@PathVariable UUID id) {
        return runQueryService.findAuditEventsByRunId(id);
    }
}
