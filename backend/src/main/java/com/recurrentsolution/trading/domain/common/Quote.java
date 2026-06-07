package com.recurrentsolution.trading.domain.common;

import java.time.Instant;
import java.util.Objects;

/**
 * Quote — an immutable snapshot of market data for a single instrument at a point in time.
 *
 * <h2>Why a Quote value object?</h2>
 * <p>The tick data arriving from Kite's WebSocket is raw numeric data. Wrapping it
 * in a {@code Quote} value object serves two purposes:</p>
 * <ol>
 *   <li><strong>Domain semantics</strong> — Instead of passing a {@code double ltp} around,
 *       we pass a {@code Quote} that says "this is a complete market snapshot at this instant."
 *       The Strategy's {@code evaluate()} method receives a {@code Map<Instrument, Quote>},
 *       making it obvious what information is available.</li>
 *   <li><strong>Atomic consistency</strong> — All fields (LTP, bid, ask, volume) are
 *       captured at the same tick. There is no risk of reading LTP from one tick and
 *       volume from the next.</li>
 * </ol>
 *
 * <h2>Optional fields</h2>
 * {@code bidPrice} and {@code askPrice} may be 0 for instruments that only send LTP-mode
 * ticks (e.g. index constituents). Callers must check before using them in spread
 * calculations.
 *
 * <h2>QuoteCache lifecycle</h2>
 * {@code QuoteCache} is a {@code ConcurrentHashMap<Instrument, Quote>}. Each arriving
 * tick replaces the previous {@code Quote} atomically (map.put is atomic for the
 * reference update). The old {@code Quote} is discarded. No mutation occurs.
 *
 * <h2>Architecture note</h2>
 * ZERO Spring/JPA imports. This is a pure domain concept.
 */
public final class Quote {

    private final Instrument instrument;
    private final Money lastTradedPrice;
    private final Money bidPrice;
    private final Money askPrice;
    private final long  volume;
    private final Instant receivedAt;

    private Quote(
            Instrument instrument,
            Money lastTradedPrice,
            Money bidPrice,
            Money askPrice,
            long volume,
            Instant receivedAt) {
        this.instrument      = Objects.requireNonNull(instrument,      "instrument must not be null");
        this.lastTradedPrice = Objects.requireNonNull(lastTradedPrice, "lastTradedPrice must not be null");
        this.bidPrice        = Objects.requireNonNull(bidPrice,        "bidPrice must not be null");
        this.askPrice        = Objects.requireNonNull(askPrice,        "askPrice must not be null");
        this.receivedAt      = Objects.requireNonNull(receivedAt,      "receivedAt must not be null");
        if (volume < 0) throw new IllegalArgumentException("volume must not be negative");
        this.volume = volume;
    }

    // ── Factory methods ──────────────────────────────────────────────

    /**
     * Full quote with all market depth fields (Level 1 tick from Kite).
     */
    public static Quote of(
            Instrument instrument,
            Money lastTradedPrice,
            Money bidPrice,
            Money askPrice,
            long volume,
            Instant receivedAt) {
        return new Quote(instrument, lastTradedPrice, bidPrice, askPrice, volume, receivedAt);
    }

    /**
     * LTP-only quote — used for indices like NIFTY where bid/ask are not published.
     * Bid and ask are set to ZERO, which callers must handle.
     */
    public static Quote ltpOnly(Instrument instrument, Money lastTradedPrice, Instant receivedAt) {
        return new Quote(instrument, lastTradedPrice, Money.ZERO, Money.ZERO, 0L, receivedAt);
    }

    // ── Accessors ────────────────────────────────────────────────────

    /** The instrument this quote belongs to. */
    public Instrument instrument() {
        return instrument;
    }

    /** Last traded price (LTP). Always present. */
    public Money lastTradedPrice() {
        return lastTradedPrice;
    }

    /** Best bid price. May be ZERO for LTP-only instruments. */
    public Money bidPrice() {
        return bidPrice;
    }

    /** Best ask price. May be ZERO for LTP-only instruments. */
    public Money askPrice() {
        return askPrice;
    }

    /** Total traded volume in the current session. */
    public long volume() {
        return volume;
    }

    /** When this quote was received by the application. Always UTC. */
    public Instant receivedAt() {
        return receivedAt;
    }

    /**
     * Returns true if bid and ask data are available.
     * A quote has spread data when bid > 0 and ask > 0.
     */
    public boolean hasSpreadData() {
        return bidPrice.isPositive() && askPrice.isPositive();
    }

    /**
     * Mid-price: average of bid and ask.
     * Useful for P&L mark-to-market when execution at LTP is not realistic.
     * Callers must check {@link #hasSpreadData()} before calling this.
     */
    public Money midPrice() {
        if (!hasSpreadData()) {
            return lastTradedPrice;
        }
        return bidPrice.add(askPrice).multiply(new java.math.BigDecimal("0.5"));
    }

    // ── Object contract ──────────────────────────────────────────────

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Quote that)) return false;
        return volume == that.volume
                && Objects.equals(instrument,      that.instrument)
                && Objects.equals(lastTradedPrice, that.lastTradedPrice)
                && Objects.equals(bidPrice,        that.bidPrice)
                && Objects.equals(askPrice,        that.askPrice)
                && Objects.equals(receivedAt,      that.receivedAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(instrument, lastTradedPrice, bidPrice, askPrice, volume, receivedAt);
    }

    @Override
    public String toString() {
        return "Quote{" + instrument.tradingSymbol()
                + " ltp=" + lastTradedPrice
                + " bid=" + bidPrice
                + " ask=" + askPrice
                + " vol=" + volume
                + " at=" + receivedAt + "}";
    }
}
