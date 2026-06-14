package com.recurrentsolution.trading.application.service;

/**
 * @deprecated Order updates are handled exclusively by {@code RunOrchestrator}
 * on the per-run executor (single-writer pipeline). This type is retained only
 * so existing Spring bean wiring does not break during migration.
 */
@Deprecated
@org.springframework.stereotype.Service
public class OrderUpdateHandler {
    // Listener removed — see RunOrchestrator.onOrderUpdate
}
