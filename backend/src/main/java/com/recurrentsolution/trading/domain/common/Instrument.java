package com.recurrentsolution.trading.domain.common;

import java.util.Objects;

/**
 * Instrument — an immutable value object identifying a tradable security.
 *
 * <h2>Why an Instrument value object?</h2>
 * <p>The application deals with many instruments simultaneously — the legs of a
 * spread strategy each cover a different strike/expiry. Using raw {@code long}
 * or {@code String} fields throughout the codebase leads to errors like passing
 * an instrument token where a symbol is expected. An {@code Instrument} bundles
 * the three pieces of identity that Kite's API requires:</p>
 * <ul>
 *   <li>{@code token} — the integer token used by Kite's WebSocket for tick data</li>
 *   <li>{@code tradingSymbol} — the human-readable symbol (e.g. {@code NIFTY24JUN21000CE})</li>
 *   <li>{@code exchange} — the exchange segment (e.g. {@code NFO}, {@code NSE})</li>
 * </ul>
 *
 * <h2>Equality</h2>
 * Two instruments are equal if and only if their {@code token} matches.
 * The token is the canonical identifier assigned by the exchange. Symbol names
 * can differ between brokers; the token does not.
 *
 * <h2>QuoteCache and subscription registry keying</h2>
 * {@code QuoteCache} is a {@code Map<Instrument, Quote>}. Because {@code Instrument}
 * implements value-based equality, the same instrument can be used as a key from
 * any context without reference identity concerns.
 *
 * <h2>Architecture note</h2>
 * ZERO Spring/JPA imports. This is a pure domain concept.
 */
public final class Instrument {

    private final long token;
    private final String tradingSymbol;
    private final String exchange;

    private Instrument(long token, String tradingSymbol, String exchange) {
        if (token <= 0) throw new IllegalArgumentException("Instrument token must be positive, got: " + token);
        this.token        = token;
        this.tradingSymbol = Objects.requireNonNull(tradingSymbol, "tradingSymbol must not be null").strip();
        this.exchange      = Objects.requireNonNull(exchange,      "exchange must not be null").strip().toUpperCase();
        if (this.tradingSymbol.isBlank()) throw new IllegalArgumentException("tradingSymbol must not be blank");
        if (this.exchange.isBlank())      throw new IllegalArgumentException("exchange must not be blank");
    }

    // ── Factory ──────────────────────────────────────────────────────

    public static Instrument of(long token, String tradingSymbol, String exchange) {
        return new Instrument(token, tradingSymbol, exchange);
    }

    // ── Accessors ────────────────────────────────────────────────────

    /** Kite WebSocket token used to subscribe to tick data. */
    public long token() {
        return token;
    }

    /** Human-readable trading symbol (e.g. {@code NIFTY24JUN21000CE}). */
    public String tradingSymbol() {
        return tradingSymbol;
    }

    /**
     * Exchange segment (e.g. {@code NFO} for futures/options, {@code NSE} for equity).
     * Always uppercase.
     */
    public String exchange() {
        return exchange;
    }

    // ── Object contract ──────────────────────────────────────────────

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Instrument that)) return false;
        return token == that.token;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(token);
    }

    @Override
    public String toString() {
        return exchange + ":" + tradingSymbol + "[" + token + "]";
    }
}
