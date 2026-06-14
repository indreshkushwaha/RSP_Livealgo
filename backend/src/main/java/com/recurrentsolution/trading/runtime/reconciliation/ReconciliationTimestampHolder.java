package com.recurrentsolution.trading.runtime.reconciliation;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Tracks the timestamp of the last completed reconciliation cycle (any run).
 */
@Component
public class ReconciliationTimestampHolder {

    private final AtomicReference<Instant> lastReconciliationAt = new AtomicReference<>();

    public void record(Instant at) {
        lastReconciliationAt.set(at);
    }

    public Instant lastReconciliationAt() {
        return lastReconciliationAt.get();
    }
}
