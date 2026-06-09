package com.recurrentsolution.trading.domain.leg;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.pair.PairRole;
import com.recurrentsolution.trading.shared.exception.InvalidStateTransitionException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * Leg — one side of a multi-leg options spread within a Run.
 *
 * <h2>What is a Leg?</h2>
 * For a Nifty ATM Short Straddle, a Run has two legs:
 * <ul>
 *   <li>Leg 1: SELL 1 lot NIFTY 22500 CE (expiry 2024-06-13)</li>
 *   <li>Leg 2: SELL 1 lot NIFTY 22500 PE (expiry 2024-06-13)</li>
 * </ul>
 * Future strategies (strangles, iron condors) will have 4 legs.
 *
 * <h2>Leg lifecycle</h2>
 * <pre>
 *   PENDING
 *     │ (entry order placed)
 *     ▼
 *   ENTRY_ORDERED
 *     │ (broker confirms fill)
 *     ▼
 *   ACTIVE ◄──── (also: RECOVERY_PENDING → back to ACTIVE after recovery)
 *     │ (exit order placed)
 *     ▼
 *   EXIT_ORDERED
 *     │ (broker confirms fill)
 *     ▼
 *   CLOSED
 *
 *   FAILED: terminal — order rejected or unrecoverable
 * </pre>
 *
 * <h2>P&L on a Leg</h2>
 * For a short position (SELL side):
 * {@code legPnl = (entryPrice - exitPrice) × quantity}
 *
 * A short straddle profit when the price you sold at is higher than
 * the price you bought back at. If you sold at ₹200 and bought back at ₹150:
 * {@code (200 - 150) × 50 = ₹2,500 profit per leg}.
 *
 * <h2>Architecture note</h2>
 * Pure Java domain object — ZERO Spring/JPA annotations.
 */
public class Leg {

    private static final Map<LegStatus, Set<LegStatus>> VALID_TRANSITIONS = Map.of(
        LegStatus.PENDING,        EnumSet.of(LegStatus.ENTRY_ORDERED, LegStatus.FAILED),
        LegStatus.ENTRY_ORDERED,  EnumSet.of(LegStatus.ACTIVE, LegStatus.FAILED),
        LegStatus.ACTIVE,         EnumSet.of(LegStatus.EXIT_ORDERED, LegStatus.FAILED),
        LegStatus.EXIT_ORDERED,   EnumSet.of(LegStatus.CLOSED, LegStatus.ACTIVE, LegStatus.FAILED),
        LegStatus.CLOSED,         Collections.emptySet(),
        LegStatus.FAILED,         Collections.emptySet()
    );

    // ── Identity ──────────────────────────────────────────────────────────
    private final UUID       id;
    private final UUID       runId;
    private final int        legNumber;    // 1-based position in the strategy

    // ── Instrument ────────────────────────────────────────────────────────
    private final Instrument instrument;
    private final OptionType optionType;
    private final String     side;         // "BUY" or "SELL"
    private final int        quantity;     // total qty (positive; sign encoded in side)
    private final Money      strikePrice;
    private final LocalDate  expiryDate;  // the option contract's expiry

    // ── Pair linkage (phase spread) ───────────────────────────────────────
    private final UUID       pairId;      // nullable — set for 4-leg phase spread
    private final PairRole   pairRole;    // nullable — SHORT or LONG within the pair

    // ── Mutable state ─────────────────────────────────────────────────────
    private LegStatus status;

    // ── Entry fill (populated when ENTRY_ORDERED → ACTIVE) ───────────────
    private UUID   entryOrderId;   // broker_order.id (app-managed, no DB FK)
    private Money  entryPrice;
    private Instant entryAt;

    // ── Exit fill (populated when EXIT_ORDERED → CLOSED) ─────────────────
    private UUID   exitOrderId;    // broker_order.id (app-managed, no DB FK)
    private Money  exitPrice;
    private Instant exitAt;

    // ── P&L (computed on close) ───────────────────────────────────────────
    private Money legPnl;

    // ── Audit ─────────────────────────────────────────────────────────────
    private final Instant createdAt;
    private Instant       updatedAt;

    // ── Private constructor ───────────────────────────────────────────────
    private Leg(
            UUID id,
            UUID runId,
            int legNumber,
            Instrument instrument,
            OptionType optionType,
            String side,
            int quantity,
            Money strikePrice,
            LocalDate expiryDate,
            UUID pairId,
            PairRole pairRole,
            LegStatus status,
            UUID entryOrderId,
            Money entryPrice,
            Instant entryAt,
            UUID exitOrderId,
            Money exitPrice,
            Instant exitAt,
            Money legPnl,
            Instant createdAt,
            Instant updatedAt) {
        this.id           = Objects.requireNonNull(id);
        this.runId        = Objects.requireNonNull(runId);
        this.legNumber    = legNumber;
        this.instrument   = Objects.requireNonNull(instrument);
        this.optionType   = Objects.requireNonNull(optionType);
        this.side         = Objects.requireNonNull(side);
        this.quantity     = quantity;
        this.strikePrice  = Objects.requireNonNull(strikePrice);
        this.expiryDate   = Objects.requireNonNull(expiryDate);
        this.pairId       = pairId;
        this.pairRole     = pairRole;
        this.status       = Objects.requireNonNull(status);
        this.entryOrderId = entryOrderId;
        this.entryPrice   = entryPrice;
        this.entryAt      = entryAt;
        this.exitOrderId  = exitOrderId;
        this.exitPrice    = exitPrice;
        this.exitAt       = exitAt;
        this.legPnl       = legPnl;
        this.createdAt    = Objects.requireNonNull(createdAt);
        this.updatedAt    = Objects.requireNonNull(updatedAt);
    }

    // ── Factory: create a new Leg ─────────────────────────────────────────

    /**
     * Create a new Leg in PENDING state.
     * Called by the RunOrchestrator when processing an {@code EnterSpreadAction}.
     *
     * @param runId       the Run this leg belongs to
     * @param legNumber   1-based position (1 = CE, 2 = PE for a straddle)
     * @param instrument  the specific option contract
     * @param optionType  CE or PE
     * @param isBuy       true = BUY (long), false = SELL (short/write)
     * @param quantity    total quantity in units (not lots)
     * @param strikePrice the option strike price
     */
    public static Leg create(
            UUID runId,
            int legNumber,
            Instrument instrument,
            OptionType optionType,
            boolean isBuy,
            int quantity,
            Money strikePrice,
            LocalDate expiryDate) {
        return create(runId, legNumber, instrument, optionType, isBuy, quantity, strikePrice, expiryDate, null, null);
    }

    public static Leg create(
            UUID runId,
            int legNumber,
            Instrument instrument,
            OptionType optionType,
            boolean isBuy,
            int quantity,
            Money strikePrice,
            LocalDate expiryDate,
            UUID pairId,
            PairRole pairRole) {
        if (quantity <= 0) throw new IllegalArgumentException("quantity must be positive, got: " + quantity);
        if (legNumber <= 0) throw new IllegalArgumentException("legNumber must be positive, got: " + legNumber);
        Instant now = Instant.now();
        return new Leg(
            UUID.randomUUID(),
            Objects.requireNonNull(runId),
            legNumber,
            instrument,
            optionType,
            isBuy ? "BUY" : "SELL",
            quantity,
            strikePrice,
            Objects.requireNonNull(expiryDate),
            pairId,
            pairRole,
            LegStatus.PENDING,
            null, null, null, null, null, null, null,
            now, now
        );
    }

    /**
     * Reconstitute a Leg from persistent storage. Called only by the JPA adapter.
     */
    public static Leg reconstitute(
            UUID id,
            UUID runId,
            int legNumber,
            Instrument instrument,
            OptionType optionType,
            String side,
            int quantity,
            Money strikePrice,
            LocalDate expiryDate,
            UUID pairId,
            PairRole pairRole,
            LegStatus status,
            UUID entryOrderId,
            Money entryPrice,
            Instant entryAt,
            UUID exitOrderId,
            Money exitPrice,
            Instant exitAt,
            Money legPnl,
            Instant createdAt,
            Instant updatedAt) {
        return new Leg(id, runId, legNumber, instrument, optionType, side, quantity, strikePrice, expiryDate,
                pairId, pairRole, status, entryOrderId, entryPrice, entryAt,
                exitOrderId, exitPrice, exitAt, legPnl, createdAt, updatedAt);
    }

    // ── Business methods ──────────────────────────────────────────────────

    /**
     * Transition the Leg to a new status.
     * Validates against the leg state machine.
     */
    public void transitionTo(LegStatus to) {
        Set<LegStatus> allowed = VALID_TRANSITIONS.getOrDefault(this.status, EnumSet.noneOf(LegStatus.class));
        if (!allowed.contains(to)) {
            throw new InvalidStateTransitionException(
                "Leg " + id + " (run=" + runId + "): invalid transition "
                + this.status + " → " + to + ". Allowed: " + allowed
            );
        }
        this.status    = to;
        this.updatedAt = Instant.now();
    }

    /**
     * Record that an entry order has been placed for this leg.
     * Transitions status from PENDING to ENTRY_ORDERED.
     *
     * @param orderId the internal {@code broker_order.id} for the placed order
     */
    public void recordEntryOrderPlaced(UUID orderId) {
        this.entryOrderId = Objects.requireNonNull(orderId);
        transitionTo(LegStatus.ENTRY_ORDERED);
    }

    /**
     * Record that the entry order has been filled by the exchange.
     * Transitions status from ENTRY_ORDERED to ACTIVE.
     *
     * @param averagePrice  the actual fill price from the broker
     * @param filledAt      when the fill was confirmed
     */
    public void recordEntryFilled(Money averagePrice, Instant filledAt) {
        this.entryPrice = Objects.requireNonNull(averagePrice);
        this.entryAt    = Objects.requireNonNull(filledAt);
        transitionTo(LegStatus.ACTIVE);
    }

    /**
     * Record that an exit order has been placed for this leg.
     * Transitions status from ACTIVE to EXIT_ORDERED.
     *
     * @param orderId the internal {@code broker_order.id} for the exit order
     */
    public void recordExitOrderPlaced(UUID orderId) {
        this.exitOrderId = Objects.requireNonNull(orderId);
        transitionTo(LegStatus.EXIT_ORDERED);
    }

    /**
     * Record that the exit order has been filled. Closes the leg.
     * Transitions status from EXIT_ORDERED to CLOSED and computes P&L.
     *
     * @param averagePrice  the actual exit fill price
     * @param filledAt      when the fill was confirmed
     */
    public void recordExitFilled(Money averagePrice, Instant filledAt) {
        this.exitPrice = Objects.requireNonNull(averagePrice);
        this.exitAt    = Objects.requireNonNull(filledAt);
        this.legPnl    = calculatePnl(averagePrice);
        transitionTo(LegStatus.CLOSED);
    }

    /**
     * Calculate the P&L for this leg given an exit price.
     * Can be called on open legs for mark-to-market purposes.
     *
     * <p>Short (SELL): profit when price falls → {@code (entry - current) × qty}</p>
     * <p>Long  (BUY):  profit when price rises → {@code (current - entry) × qty}</p>
     */
    public Money calculatePnl(Money currentPrice) {
        if (entryPrice == null) return Money.ZERO;
        if (isSell()) {
            return entryPrice.subtract(currentPrice).multiply(quantity);
        } else {
            return currentPrice.subtract(entryPrice).multiply(quantity);
        }
    }

    // ── Accessors / predicates ────────────────────────────────────────────

    public boolean isBuy()    { return "BUY".equals(side);  }
    public boolean isSell()   { return "SELL".equals(side); }
    public boolean isOpen()   { return status == LegStatus.ACTIVE || status == LegStatus.ENTRY_ORDERED || status == LegStatus.EXIT_ORDERED; }
    public boolean isClosed() { return status == LegStatus.CLOSED; }
    public boolean isFailed() { return status == LegStatus.FAILED; }

    public UUID        id()            { return id;           }
    public UUID        runId()         { return runId;        }
    public int         legNumber()     { return legNumber;    }
    public Instrument  instrument()    { return instrument;   }
    public OptionType  optionType()    { return optionType;   }
    public String      side()          { return side;         }
    public int         quantity()      { return quantity;     }
    public Money       strikePrice()   { return strikePrice;  }
    public LocalDate   expiryDate()    { return expiryDate;   }
    public UUID        pairId()        { return pairId;       }
    public PairRole    pairRole()      { return pairRole;     }
    public LegStatus   status()        { return status;       }
    public UUID        entryOrderId()  { return entryOrderId; }
    public Money       entryPrice()    { return entryPrice;   }
    public Instant     entryAt()       { return entryAt;      }
    public UUID        exitOrderId()   { return exitOrderId;  }
    public Money       exitPrice()     { return exitPrice;    }
    public Instant     exitAt()        { return exitAt;       }
    public Money       legPnl()        { return legPnl;       }
    public Instant     createdAt()     { return createdAt;    }
    public Instant     updatedAt()     { return updatedAt;    }

    // ── Object contract ───────────────────────────────────────────────────

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Leg leg)) return false;
        return Objects.equals(id, leg.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "Leg{id=" + id + " run=" + runId + " #" + legNumber
               + " " + side + " " + optionType + " qty=" + quantity
               + " status=" + status + "}";
    }
}
