package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.common.Quote;
import com.recurrentsolution.trading.domain.leg.OptionType;
import com.recurrentsolution.trading.domain.strategy.StrategyNames;
import com.recurrentsolution.trading.domain.strategy.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * ShortStraddleStrategy — sells ATM call and put at entry, squares off on max-loss or
 * profit-target breach.
 *
 * <h2>Strategy description</h2>
 * <p>A short straddle collects premium by selling both an ATM call (CE) and ATM put (PE)
 * on the same underlying with the same strike and expiry. The position profits if the
 * underlying stays near the strike (premium decays). It loses if the underlying moves
 * significantly in either direction.</p>
 *
 * <h2>Entry logic (AWAITING_ENTRY state)</h2>
 * <ol>
 *   <li>Requires a spot quote for the underlying (instrument with the run's target symbol).</li>
 *   <li>Rounds the spot price to the nearest valid strike step (50 for Nifty, 100 for BankNifty).</li>
 *   <li>Looks up CE and PE instruments at that strike from the subscribed instruments map.</li>
 *   <li>Returns {@link EnterSpreadAction} with two leg definitions if both instruments are found.</li>
 * </ol>
 *
 * <h2>Exit logic (ACTIVE state)</h2>
 * <ul>
 *   <li><strong>Max-loss breach</strong>: checked by the orchestrator before calling the strategy;
 *       the strategy also validates it here for defence-in-depth.</li>
 *   <li><strong>Profit target</strong>: when unrealised P&L ≥ 50% of the initial premium collected.</li>
 * </ul>
 *
 * <h2>Important limitations</h2>
 * <p>This strategy does NOT select option instruments itself — it requires that the
 * subscribed instruments list already contains the CE and PE at the chosen strike.
 * In Phase 16, the {@code InstrumentResolverService} will populate this list before
 * the run is started. For Phase 15, the resolver is out-of-scope; the strategy signals
 * a no-op if the required instruments are not yet subscribed.</p>
 *
 * <h2>Architecture note</h2>
 * Runtime layer — no Spring/JPA annotations except {@code @Component} for auto-registration.
 * This class is a pure function from market data to action. It has NO side effects.
 */
@Component
public class ShortStraddleStrategy implements Strategy {

    private static final Logger log = LoggerFactory.getLogger(ShortStraddleStrategy.class);

    /** Name stored in the {@code run.strategy_name} column. MUST be stable across restarts. */
    public static final String NAME = StrategyNames.SHORT_STRADDLE;

    /** Profit target: square off when cumulative P&L reaches this fraction of collected premium. */
    private static final BigDecimal PROFIT_TARGET_RATIO = new BigDecimal("0.50");

    /** Strike rounding step for Nifty options (nearest 50). */
    private static final BigDecimal NIFTY_STRIKE_STEP = new BigDecimal("50");

    /** Strike rounding step for BankNifty options (nearest 100). */
    private static final BigDecimal BANKNIFTY_STRIKE_STEP = new BigDecimal("100");

    @Override
    public String name() {
        return NAME;
    }

    // ── Main evaluation entry point ───────────────────────────────────────

    @Override
    public StrategyAction evaluate(StrategyContext ctx, Map<Instrument, Quote> quotes) {
        return switch (ctx.status()) {
            case AWAITING_ENTRY -> evaluateEntry(ctx, quotes);
            case ACTIVE         -> evaluateExit(ctx, quotes);
            default             -> NoOpAction.INSTANCE;
        };
    }

    // ── Entry evaluation ──────────────────────────────────────────────────

    private StrategyAction evaluateEntry(StrategyContext ctx, Map<Instrument, Quote> quotes) {
        // Need at least one quote to determine the spot price
        if (quotes.isEmpty()) {
            log.debug("ShortStraddle runId={}: no quotes yet, skipping entry", ctx.runId());
            return NoOpAction.INSTANCE;
        }

        // Find the spot quote for the target underlying (e.g. "NIFTY 50", "BANKNIFTY")
        Optional<Quote> spotQuote = quotes.values().stream()
                .filter(q -> q.instrument().tradingSymbol().toUpperCase()
                              .contains(ctx.targetInstrument().toUpperCase()))
                .filter(q -> !q.instrument().tradingSymbol().toUpperCase().contains("CE"))
                .filter(q -> !q.instrument().tradingSymbol().toUpperCase().contains("PE"))
                .findFirst();

        if (spotQuote.isEmpty()) {
            log.debug("ShortStraddle runId={}: no spot quote for {}, skipping entry",
                      ctx.runId(), ctx.targetInstrument());
            return NoOpAction.INSTANCE;
        }

        Money spotPrice = spotQuote.get().lastTradedPrice();
        BigDecimal strikeStep = resolveStrikeStep(ctx.targetInstrument());
        BigDecimal atmStrike  = roundToNearestStrike(spotPrice.amount(), strikeStep);

        // Find the CE instrument at ATM strike from the subscribed list
        Optional<Instrument> ceInstrument = ctx.subscribedInstruments().stream()
                .filter(i -> i.tradingSymbol().toUpperCase().endsWith("CE"))
                .filter(i -> strikeMatches(i, atmStrike))
                .findFirst();

        Optional<Instrument> peInstrument = ctx.subscribedInstruments().stream()
                .filter(i -> i.tradingSymbol().toUpperCase().endsWith("PE"))
                .filter(i -> strikeMatches(i, atmStrike))
                .findFirst();

        if (ceInstrument.isEmpty() || peInstrument.isEmpty()) {
            log.debug("ShortStraddle runId={}: ATM strike {} CE/PE not yet subscribed. CE={} PE={}",
                      ctx.runId(), atmStrike, ceInstrument.isPresent(), peInstrument.isPresent());
            return NoOpAction.INSTANCE;
        }

        // Verify both options have live quotes
        Quote ceQuote = quotes.get(ceInstrument.get());
        Quote peQuote = quotes.get(peInstrument.get());
        if (ceQuote == null || peQuote == null) {
            log.debug("ShortStraddle runId={}: CE/PE quotes not yet received", ctx.runId());
            return NoOpAction.INSTANCE;
        }

        log.info("ShortStraddle runId={}: entering at ATM strike {} | CE LTP={} PE LTP={}",
                 ctx.runId(), atmStrike, ceQuote.lastTradedPrice(), peQuote.lastTradedPrice());

        Money strikePrice = Money.of(atmStrike);

        return new EnterSpreadAction(List.of(
            new EnterSpreadAction.LegDefinition(
                ceInstrument.get(), OptionType.CE, false,
                ctx.totalQuantity(), strikePrice, ctx.expiryDate()
            ),
            new EnterSpreadAction.LegDefinition(
                peInstrument.get(), OptionType.PE, false,
                ctx.totalQuantity(), strikePrice, ctx.expiryDate()
            )
        ));
    }

    // ── Exit evaluation ───────────────────────────────────────────────────

    private StrategyAction evaluateExit(StrategyContext ctx, Map<Instrument, Quote> quotes) {
        // Defence-in-depth: orchestrator already checks this, but strategy is the last line
        if (ctx.unrealisedPnl().isLessThan(ctx.maxLossLimit().negate())) {
            String reason = String.format("Max loss breached: unrealised PnL %s < -%s",
                                          ctx.unrealisedPnl(), ctx.maxLossLimit());
            log.warn("ShortStraddle runId={}: {}", ctx.runId(), reason);
            return new SquareOffAction(reason);
        }

        // Check profit target: when unrealised P&L >= 50% of estimated initial premium
        // Initial premium is estimated from the current premium of open legs
        BigDecimal estimatedPremium = estimateInitialPremium(ctx, quotes);
        if (estimatedPremium.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal profitTarget = estimatedPremium.multiply(PROFIT_TARGET_RATIO);
            Money profitTargetMoney = Money.of(profitTarget);
            if (ctx.unrealisedPnl().isGreaterThan(profitTargetMoney)) {
                String reason = String.format("Profit target %.0f%% reached: pnl=%s target=%s",
                                              PROFIT_TARGET_RATIO.multiply(BigDecimal.valueOf(100)),
                                              ctx.unrealisedPnl(), profitTargetMoney);
                log.info("ShortStraddle runId={}: {}", ctx.runId(), reason);
                return new SquareOffAction(reason);
            }
        }

        return NoOpAction.INSTANCE;
    }

    // ── Recovery handling ─────────────────────────────────────────────────

    @Override
    public StrategyAction onOrderFailure(StrategyContext ctx, String failedOrderId, String reason) {
        log.warn("ShortStraddle runId={}: order failure orderId={} reason={}",
                 ctx.runId(), failedOrderId, reason);
        // Allow one retry attempt; if legs are already partially open the risk is asymmetric,
        // so we allow a retry to restore the position to its intended state.
        return new RecoveryAction(failedOrderId, reason, true);
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    private BigDecimal resolveStrikeStep(String targetInstrument) {
        String upper = targetInstrument.toUpperCase();
        if (upper.contains("BANKNIFTY") || upper.contains("BANK")) {
            return BANKNIFTY_STRIKE_STEP;
        }
        return NIFTY_STRIKE_STEP;
    }

    /**
     * Round a price to the nearest option strike step.
     * e.g. 21437 → 21450 (nearest 50), 44753 → 44800 (nearest 100)
     */
    private BigDecimal roundToNearestStrike(BigDecimal price, BigDecimal step) {
        return price.divide(step, 0, RoundingMode.HALF_UP).multiply(step);
    }

    /**
     * Check whether an instrument's trading symbol encodes the given strike.
     * Kite option symbols follow the format: NIFTY23JUN21500CE
     * The strike is the numeric part before CE/PE.
     */
    private boolean strikeMatches(Instrument instrument, BigDecimal targetStrike) {
        String symbol = instrument.tradingSymbol().toUpperCase();
        // Remove trailing CE or PE
        String withoutType = symbol.endsWith("CE") ? symbol.substring(0, symbol.length() - 2)
                                                   : symbol.substring(0, symbol.length() - 2);
        // Extract the trailing numeric portion (the strike)
        int digitStart = withoutType.length() - 1;
        while (digitStart >= 0 && Character.isDigit(withoutType.charAt(digitStart))) {
            digitStart--;
        }
        if (digitStart >= withoutType.length() - 1) return false;
        String strikeStr = withoutType.substring(digitStart + 1);
        try {
            BigDecimal strike = new BigDecimal(strikeStr);
            return strike.compareTo(targetStrike) == 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * Estimate the initial premium collected, used for profit-target calculation.
     * Approximates using current LTP of open legs (a rough upper bound).
     */
    private BigDecimal estimateInitialPremium(StrategyContext ctx, Map<Instrument, Quote> quotes) {
        BigDecimal total = BigDecimal.ZERO;
        for (Instrument instrument : ctx.subscribedInstruments()) {
            Quote q = quotes.get(instrument);
            if (q != null && q.lastTradedPrice().isPositive()) {
                total = total.add(q.lastTradedPrice().amount()
                                   .multiply(BigDecimal.valueOf(ctx.totalQuantity())));
            }
        }
        return total;
    }
}
