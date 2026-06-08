package com.recurrentsolution.trading.interfaces.rest;

import com.recurrentsolution.trading.application.dto.AuditEventResponse;
import com.recurrentsolution.trading.application.usecase.RunQueryService;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * AuditController — admin-facing endpoint for the global audit log viewer.
 *
 * <h2>Route</h2>
 * {@code GET /v1/audit} — returns a paginated, filterable view of ALL audit events
 * across every run, sorted by {@code occurred_at DESC} (latest first).
 *
 * <h2>Filters</h2>
 * <ul>
 *   <li>{@code severity}  — exact match: DEBUG | INFO | WARN | ERROR | CRITICAL</li>
 *   <li>{@code search}    — free-text substring matched against message, eventType, source</li>
 *   <li>{@code page} / {@code size} — standard pagination</li>
 * </ul>
 *
 * <h2>Why a separate controller instead of adding to RunController?</h2>
 * This endpoint is cross-run (not scoped to a single run ID), and in a future
 * phase it will receive its own role-based access control (admin only).
 * Keeping it in its own controller makes that boundary explicit.
 */
@RestController
@RequestMapping("/v1/audit")
public class AuditController {

    private final RunQueryService runQueryService;

    public AuditController(RunQueryService runQueryService) {
        this.runQueryService = runQueryService;
    }

    /**
     * List all audit events across all runs — latest first, paginated.
     *
     * @param page     0-based page index (default 0)
     * @param size     page size, capped at 200 (default 50)
     * @param severity optional severity filter (DEBUG/INFO/WARN/ERROR/CRITICAL)
     * @param search   optional free-text filter (matches message, eventType, source)
     * @return Spring Data {@link Page} serialised as a standard pagination envelope
     */
    @GetMapping
    public Page<AuditEventResponse> listAuditEvents(
            @RequestParam(defaultValue = "0")  int    page,
            @RequestParam(defaultValue = "50") int    size,
            @RequestParam(required = false)    String severity,
            @RequestParam(required = false)    String search) {
        return runQueryService.findAllAuditEvents(page, size, severity, search);
    }
}
