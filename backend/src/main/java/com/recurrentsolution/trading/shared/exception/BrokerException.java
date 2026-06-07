package com.recurrentsolution.trading.shared.exception;

/**
 * Thrown when a broker API call fails.
 *
 * This is distinct from {@link TradingException} because broker failures
 * require a specific recovery path — reconciliation must verify the actual
 * state at the broker before retrying.
 *
 * <h2>REST mapping</h2>
 * The global exception handler maps this to HTTP 502 (Bad Gateway),
 * because the failure is in an upstream service (Zerodha), not in our logic.
 */
public class BrokerException extends TradingException {

    /** Whether this exception represents a network-level failure (vs application-level rejection). */
    private final boolean networkFailure;

    public BrokerException(String message) {
        super(message);
        this.networkFailure = false;
    }

    public BrokerException(String message, Throwable cause, boolean networkFailure) {
        super(message, cause);
        this.networkFailure = networkFailure;
    }

    /**
     * Returns true if the failure was at network/HTTP level — meaning we cannot
     * determine whether the broker received and processed our request.
     * When true, the {@code broker_order.order_status} should be set to
     * {@code PLACEMENT_FAILED} and reconciliation triggered immediately.
     */
    public boolean isNetworkFailure() {
        return networkFailure;
    }
}
