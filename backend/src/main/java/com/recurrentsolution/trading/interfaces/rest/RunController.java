package com.recurrentsolution.trading.interfaces.rest;

import com.recurrentsolution.trading.application.dto.AuditEventResponse;
import com.recurrentsolution.trading.application.dto.BrokerOrderResponse;
import com.recurrentsolution.trading.application.dto.CreateRunRequest;
import com.recurrentsolution.trading.application.dto.LegResponse;
import com.recurrentsolution.trading.application.dto.RunResponse;
import com.recurrentsolution.trading.application.dto.SquareOffRunRequest;
import com.recurrentsolution.trading.application.usecase.CreateRunUseCase;
import com.recurrentsolution.trading.application.usecase.RunQueryService;
import com.recurrentsolution.trading.application.usecase.SquareOffRunUseCase;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * RunController — REST interface for all run lifecycle operations.
 *
 * <h2>URL prefix</h2>
 * All routes are under {@code /v1/runs} (the {@code /api} context path is added
 * by the server configuration in {@code application.yml}).
 * Full URL example: {@code POST http://localhost:8080/api/v1/runs}
 *
 * <h2>Authentication placeholder</h2>
 * The {@code X-User-Id} header is used as a temporary identity mechanism until
 * the auth layer is added in Phase 22. It defaults to {@code "system"} so that
 * integration tests and local development work without setting the header.
 *
 * <h2>Layer rule: controllers are thin</h2>
 * Controllers must NOT contain business logic. Every method body is one line:
 * delegate to the use case or query service. All decisions live in the application layer.
 */
@RestController
@RequestMapping("/v1/runs")
public class RunController {

    private final CreateRunUseCase   createRunUseCase;
    private final SquareOffRunUseCase squareOffRunUseCase;
    private final RunQueryService    runQueryService;

    public RunController(
            CreateRunUseCase createRunUseCase,
            SquareOffRunUseCase squareOffRunUseCase,
            RunQueryService runQueryService) {
        this.createRunUseCase    = createRunUseCase;
        this.squareOffRunUseCase = squareOffRunUseCase;
        this.runQueryService     = runQueryService;
    }

    /**
     * Create a new run in AWAITING_ENTRY state.
     *
     * <p>Responds 201 Created with the created run. The location header is NOT set
     * here — it will be added in Phase 22 when proper content negotiation is configured.</p>
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RunResponse createRun(
            @RequestBody CreateRunRequest request,
            @RequestHeader(value = "X-User-Id", defaultValue = "system") String userId) {
        return createRunUseCase.execute(request, userId);
    }

    /**
     * List all runs, most recent first.
     * Used by the RunsPage to populate the run list.
     */
    @GetMapping
    public List<RunResponse> listRuns() {
        return runQueryService.findAllRuns();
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
     * List all legs for a run, ordered by leg number.
     * Used by the RunDetailPage legs section.
     */
    @GetMapping("/{id}/legs")
    public List<LegResponse> getLegs(@PathVariable UUID id) {
        return runQueryService.findLegsByRunId(id);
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
