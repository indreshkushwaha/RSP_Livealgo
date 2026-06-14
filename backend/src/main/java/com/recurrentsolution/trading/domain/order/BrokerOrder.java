package com.recurrentsolution.trading.domain.order;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.common.TransactionSide;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * BrokerOrder — a record of a single order sent to (or attempted with) the broker.
 *
 * <h2>Why a separate BrokerOrder vs just updating the Leg?</h2>
 * One leg can produce multiple broker orders:
 * <ol>
 *   <li>Initial entry order → may be partially filled</li>
 *   <li>Second order for the unfilled remainder</li>
 *   <li>Exit (square-off) order</li>
 *   <li>Recovery order if the exit was rejected</li>
 * </ol>
 * The Leg tracks the <em>net position</em> (average fill price, total quantity).
 * BrokerOrder tracks the <em>raw order history</em> — every message we sent to Kite
 * and every response we received.
 *
 * <h2>Order status vs Leg status</h2>
 * {@code BrokerOrder.status} reflects what <strong>Kite says</strong>.
 * {@code Leg.status} reflects what the <strong>application believes</strong>.
 * The reconciliation service aligns these when they diverge
 * (e.g. Kite says COMPLETE but the WebSocket callback was missed).
 *
 * <h2>Architecture note</h2>
 * Pure Java domain object — ZERO Spring/JPA annotations.
 */
public class BrokerOrder {

    // ── Identity ──────────────────────────────────────────────────────────
    private final UUID   id;
    private final UUID   runId;
    private final UUID   legId;

    // ── Broker-assigned identifier ────────────────────────────────────────
    /** Set after a successful Kite API call. NULL if placement itself failed. */
    private String brokerOrderId;

    // ── Order parameters (immutable after creation) ───────────────────────
    private final Instrument      instrument;
    private final OrderType       orderType;
    private final ProductType     productType;
    private final TransactionSide transactionSide;
    private final int             quantity;
    private final Money           limitPrice;         // null for MARKET orders
    private final boolean         isEntryOrder;
    private final boolean         isExitOrder;

    // ── Fill tracking (mutable — updated as callbacks arrive) ────────────
    private int   filledQuantity;
    private int   pendingQuantity;
    private int   cancelledQuantity;
    private Money averagePrice;         // null until COMPLETE

    // ── Status ────────────────────────────────────────────────────────────
    private BrokerOrderStatus status;
    private String            statusMessage;   // rejection reason or error message

    // ── Timestamps ────────────────────────────────────────────────────────
    private Instant placedAt;          // when we called the Kite API
    private Instant brokerTimestamp;   // timestamp from Kite's response
    private Instant filledAt;          // when order reached COMPLETE status

    // ── Audit ─────────────────────────────────────────────────────────────
    private final Instant createdAt;
    private Instant       updatedAt;

    // ── Optimistic locking ────────────────────────────────────────────────
    private long version;

    // ── Private constructor ───────────────────────────────────────────────
    private BrokerOrder(
            UUID id,
            UUID runId,
            UUID legId,
            String brokerOrderId,
            Instrument instrument,
            OrderType orderType,
            ProductType productType,
            TransactionSide transactionSide,
            int quantity,
            Money limitPrice,
            boolean isEntryOrder,
            boolean isExitOrder,
            int filledQuantity,
            int pendingQuantity,
            int cancelledQuantity,
            Money averagePrice,
            BrokerOrderStatus status,
            String statusMessage,
            Instant placedAt,
            Instant brokerTimestamp,
            Instant filledAt,
            Instant createdAt,
            Instant updatedAt,
            long version) {
        this.id                = Objects.requireNonNull(id);
        this.runId             = Objects.requireNonNull(runId);
        this.legId             = Objects.requireNonNull(legId);
        this.brokerOrderId     = brokerOrderId;
        this.instrument        = Objects.requireNonNull(instrument);
        this.orderType         = Objects.requireNonNull(orderType);
        this.productType       = Objects.requireNonNull(productType);
        this.transactionSide   = Objects.requireNonNull(transactionSide);
        this.quantity          = quantity;
        this.limitPrice        = limitPrice;
        this.isEntryOrder      = isEntryOrder;
        this.isExitOrder       = isExitOrder;
        this.filledQuantity    = filledQuantity;
        this.pendingQuantity   = pendingQuantity;
        this.cancelledQuantity = cancelledQuantity;
        this.averagePrice      = averagePrice;
        this.status            = Objects.requireNonNull(status);
        this.statusMessage     = statusMessage;
        this.placedAt          = placedAt;
        this.brokerTimestamp   = brokerTimestamp;
        this.filledAt          = filledAt;
        this.createdAt         = Objects.requireNonNull(createdAt);
        this.updatedAt         = Objects.requireNonNull(updatedAt);
        this.version           = version;
    }

    // ── Factory: create a new BrokerOrder ────────────────────────────────

    /**
     * Create a BrokerOrder record before the order is placed with the broker.
     * Starts in {@code PENDING_PLACEMENT} status — the broker_order_id is not yet known.
     *
     * <p>The order is persisted in this state first, then the broker API is called.
     * This ensures that even if the process crashes mid-flight, the attempt is recorded.</p>
     *
     * @param runId           the run this order belongs to
     * @param legId           the leg this order is for
     * @param instrument      the instrument to trade
     * @param orderType       MARKET or LIMIT
     * @param productType     MIS (intraday) or NRML
     * @param transactionSide BUY or SELL
     * @param quantity        total quantity
     * @param limitPrice      required for LIMIT orders; null for MARKET
     * @param isEntryOrder    true if this order opens the leg position
     * @param isExitOrder     true if this order closes the leg position
     */
    public static BrokerOrder createPendingPlacement(
            UUID runId,
            UUID legId,
            Instrument instrument,
            OrderType orderType,
            ProductType productType,
            TransactionSide transactionSide,
            int quantity,
            Money limitPrice,
            boolean isEntryOrder,
            boolean isExitOrder) {
        if (quantity <= 0) throw new IllegalArgumentException("quantity must be positive, got: " + quantity);
        if (isEntryOrder && isExitOrder) throw new IllegalArgumentException("An order cannot be both entry and exit");
        Instant now = Instant.now();
        return new BrokerOrder(
            UUID.randomUUID(), runId, legId,
            null,   // brokerOrderId — not yet known
            instrument, orderType, productType, transactionSide,
            quantity, limitPrice, isEntryOrder, isExitOrder,
            0, quantity, 0,
            null,   // averagePrice — not yet filled
            BrokerOrderStatus.PENDING_PLACEMENT,
            null,   // statusMessage
            null, null, null,
            now, now, 0L
        );
    }

    /**
     * Reconstitute a BrokerOrder from persistent storage. Called only by the JPA adapter.
     */
    public static BrokerOrder reconstitute(
            UUID id,
            UUID runId,
            UUID legId,
            String brokerOrderId,
            Instrument instrument,
            OrderType orderType,
            ProductType productType,
            TransactionSide transactionSide,
            int quantity,
            Money limitPrice,
            boolean isEntryOrder,
            boolean isExitOrder,
            int filledQuantity,
            int pendingQuantity,
            int cancelledQuantity,
            Money averagePrice,
            BrokerOrderStatus status,
            String statusMessage,
            Instant placedAt,
            Instant brokerTimestamp,
            Instant filledAt,
            Instant createdAt,
            Instant updatedAt) {
        return reconstitute(id, runId, legId, brokerOrderId, instrument,
                orderType, productType, transactionSide, quantity, limitPrice,
                isEntryOrder, isExitOrder, filledQuantity, pendingQuantity, cancelledQuantity,
                averagePrice, status, statusMessage, placedAt, brokerTimestamp, filledAt,
                createdAt, updatedAt, 0L);
    }

    public static BrokerOrder reconstitute(
            UUID id,
            UUID runId,
            UUID legId,
            String brokerOrderId,
            Instrument instrument,
            OrderType orderType,
            ProductType productType,
            TransactionSide transactionSide,
            int quantity,
            Money limitPrice,
            boolean isEntryOrder,
            boolean isExitOrder,
            int filledQuantity,
            int pendingQuantity,
            int cancelledQuantity,
            Money averagePrice,
            BrokerOrderStatus status,
            String statusMessage,
            Instant placedAt,
            Instant brokerTimestamp,
            Instant filledAt,
            Instant createdAt,
            Instant updatedAt,
            long version) {
        return new BrokerOrder(id, runId, legId, brokerOrderId, instrument,
                orderType, productType, transactionSide, quantity, limitPrice,
                isEntryOrder, isExitOrder, filledQuantity, pendingQuantity, cancelledQuantity,
                averagePrice, status, statusMessage, placedAt, brokerTimestamp, filledAt,
                createdAt, updatedAt, version);
    }

    public void acknowledgePersistedVersion(long newVersion) {
        this.version = newVersion;
    }

    // ── Business methods ──────────────────────────────────────────────────

    /**
     * Record that the Kite API call succeeded and the order is now OPEN.
     * This is called immediately after the broker confirms order placement.
     *
     * @param brokerOrderId  the order ID assigned by Kite
     * @param placedAt       when the placement API call returned successfully
     */
    public void recordPlaced(String brokerOrderId, Instant placedAt) {
        this.brokerOrderId = Objects.requireNonNull(brokerOrderId);
        this.placedAt      = Objects.requireNonNull(placedAt);
        this.status        = BrokerOrderStatus.OPEN;
        this.updatedAt     = Instant.now();
    }

    /**
     * Record that the Kite API call itself failed (network error, auth error, etc.).
     * The order was never received by the exchange.
     */
    public void recordPlacementFailed(String reason) {
        this.statusMessage = reason;
        this.status        = BrokerOrderStatus.PLACEMENT_FAILED;
        this.updatedAt     = Instant.now();
    }

    /**
     * Record a fill update from the Kite order WebSocket or REST polling.
     *
     * <p>Kite sends partial fills for large orders. This method is called on every
     * update callback until the order is fully filled.</p>
     *
     * @param filledQty    cumulative filled quantity so far
     * @param averagePrice  weighted average fill price so far
     * @param brokerTs     broker's timestamp for this update
     */
    public void recordFillUpdate(int filledQty, Money averagePrice, Instant brokerTs) {
        this.filledQuantity  = filledQty;
        this.pendingQuantity = this.quantity - filledQty;
        this.averagePrice    = averagePrice;
        this.brokerTimestamp = brokerTs;
        this.updatedAt       = Instant.now();

        if (this.pendingQuantity <= 0) {
            this.status   = BrokerOrderStatus.COMPLETE;
            this.filledAt = brokerTs;
        } else if (filledQty > 0) {
            this.status = BrokerOrderStatus.PARTIAL;
        }
    }

    /**
     * Record that the exchange or Kite rejected this order.
     *
     * @param reason the rejection message from Kite
     */
    public void recordRejected(String reason) {
        this.statusMessage = reason;
        this.status        = BrokerOrderStatus.REJECTED;
        this.updatedAt     = Instant.now();
    }

    /**
     * Record that the order was cancelled before it was filled.
     */
    public void recordCancelled() {
        this.cancelledQuantity = this.pendingQuantity;
        this.pendingQuantity   = 0;
        this.status            = BrokerOrderStatus.CANCELLED;
        this.updatedAt         = Instant.now();
    }

    // ── Predicates ────────────────────────────────────────────────────────

    public boolean isFullyFilled()   { return status == BrokerOrderStatus.COMPLETE;         }
    public boolean isPartiallyFilled(){ return status == BrokerOrderStatus.PARTIAL;          }
    public boolean isPending()       { return status == BrokerOrderStatus.PENDING_PLACEMENT; }
    public boolean isOpen()          { return status == BrokerOrderStatus.OPEN || isPartiallyFilled(); }
    public boolean isTerminal() {
        return status == BrokerOrderStatus.COMPLETE
            || status == BrokerOrderStatus.CANCELLED
            || status == BrokerOrderStatus.REJECTED
            || status == BrokerOrderStatus.PLACEMENT_FAILED;
    }

    // ── Getters ───────────────────────────────────────────────────────────

    public UUID              id()                { return id;                }
    public UUID              runId()             { return runId;             }
    public UUID              legId()             { return legId;             }
    public String            brokerOrderId()     { return brokerOrderId;     }
    public Instrument        instrument()        { return instrument;        }
    public OrderType         orderType()         { return orderType;         }
    public ProductType       productType()       { return productType;       }
    public TransactionSide   transactionSide()   { return transactionSide;   }
    public int               quantity()          { return quantity;          }
    public Money             limitPrice()        { return limitPrice;        }
    public boolean           isEntryOrder()      { return isEntryOrder;      }
    public boolean           isExitOrder()       { return isExitOrder;       }
    public int               filledQuantity()    { return filledQuantity;    }
    public int               pendingQuantity()   { return pendingQuantity;   }
    public int               cancelledQuantity() { return cancelledQuantity; }
    public Money             averagePrice()      { return averagePrice;      }
    public BrokerOrderStatus status()            { return status;            }
    public String            statusMessage()     { return statusMessage;     }
    public Instant           placedAt()          { return placedAt;          }
    public Instant           brokerTimestamp()   { return brokerTimestamp;   }
    public Instant           filledAt()          { return filledAt;          }
    public Instant           createdAt()         { return createdAt;         }
    public Instant           updatedAt()         { return updatedAt;         }
    public long              version()           { return version;           }

    // ── Object contract ───────────────────────────────────────────────────

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BrokerOrder that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "BrokerOrder{id=" + id + " broker=" + brokerOrderId
               + " " + transactionSide + " " + quantity + "×" + instrument.tradingSymbol()
               + " status=" + status + "}";
    }
}
