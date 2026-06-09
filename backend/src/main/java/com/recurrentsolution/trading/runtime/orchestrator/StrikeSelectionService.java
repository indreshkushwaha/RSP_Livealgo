package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.application.port.BrokerClient;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.leg.OptionType;
import com.recurrentsolution.trading.domain.strategy.PairLegSelection;
import com.recurrentsolution.trading.domain.strategy.SpreadLegSelection;
import com.recurrentsolution.trading.domain.strategy.SpreadLegSelection.ResolvedLeg;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import com.recurrentsolution.trading.runtime.market.SensexOptionInstrument;
import com.recurrentsolution.trading.shared.exception.InvalidRequestException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Selects four spread legs from the option chain using target premium and hedge distance rules.
 */
@Service
public class StrikeSelectionService {

    private final BrokerClient brokerClient;

    public StrikeSelectionService(BrokerClient brokerClient) {
        this.brokerClient = brokerClient;
    }

    public SpreadLegSelection selectSpread(PhaseSpreadConfig config, List<SensexOptionInstrument> chain) {
        if (chain.isEmpty()) {
            throw new InvalidRequestException("optionChain", "no SENSEX options available for expiry");
        }

        Map<Instrument, Money> quotes = fetchQuotes(chain);
        int target = config.targetPremium();
        int tolerance = config.premiumTolerance();
        int hedgeDistance = config.hedgeDistance();

        SensexOptionInstrument shortCeInst = selectShortStrike(chain, OptionType.CE, target, tolerance, quotes)
                .orElseThrow(() -> new InvalidRequestException(
                        "shortCe", "no CE strike within premium tolerance of " + target));
        SensexOptionInstrument shortPeInst = selectShortStrike(chain, OptionType.PE, target, tolerance, quotes)
                .orElseThrow(() -> new InvalidRequestException(
                        "shortPe", "no PE strike within premium tolerance of " + target));

        BigDecimal longCeStrike = shortCeInst.strike().amount().add(BigDecimal.valueOf(hedgeDistance));
        BigDecimal longPeStrike = shortPeInst.strike().amount().subtract(BigDecimal.valueOf(hedgeDistance));

        SensexOptionInstrument longCeInst = findByStrikeAndType(chain, OptionType.CE, longCeStrike)
                .orElseThrow(() -> new InvalidRequestException(
                        "longCe", "no CE hedge at strike " + longCeStrike));
        SensexOptionInstrument longPeInst = findByStrikeAndType(chain, OptionType.PE, longPeStrike)
                .orElseThrow(() -> new InvalidRequestException(
                        "longPe", "no PE hedge at strike " + longPeStrike));

        return new SpreadLegSelection(
                toResolvedLeg(shortCeInst, false),
                toResolvedLeg(longCeInst, true),
                toResolvedLeg(shortPeInst, false),
                toResolvedLeg(longPeInst, true)
        );
    }

    public PairLegSelection selectCePair(PhaseSpreadConfig config, List<SensexOptionInstrument> chain) {
        return selectOneSide(config, chain, OptionType.CE, true);
    }

    public PairLegSelection selectPePair(PhaseSpreadConfig config, List<SensexOptionInstrument> chain) {
        return selectOneSide(config, chain, OptionType.PE, false);
    }

    private PairLegSelection selectOneSide(
            PhaseSpreadConfig config,
            List<SensexOptionInstrument> chain,
            OptionType type,
            boolean hedgeAdds) {
        if (chain.isEmpty()) {
            throw new InvalidRequestException("optionChain", "no SENSEX options available for expiry");
        }

        Map<Instrument, Money> quotes = fetchQuotes(chain);
        int target = config.targetPremium();
        int tolerance = config.premiumTolerance();
        int hedgeDistance = config.hedgeDistance();

        SensexOptionInstrument shortInst = selectShortStrike(chain, type, target, tolerance, quotes)
                .orElseThrow(() -> new InvalidRequestException(
                        "short" + type, "no " + type + " strike within premium tolerance of " + target));

        BigDecimal longStrike = hedgeAdds
                ? shortInst.strike().amount().add(BigDecimal.valueOf(hedgeDistance))
                : shortInst.strike().amount().subtract(BigDecimal.valueOf(hedgeDistance));

        SensexOptionInstrument longInst = findByStrikeAndType(chain, type, longStrike)
                .orElseThrow(() -> new InvalidRequestException(
                        "long" + type, "no " + type + " hedge at strike " + longStrike));

        return new PairLegSelection(
                toResolvedLeg(shortInst, false),
                toResolvedLeg(longInst, true)
        );
    }

    private Map<Instrument, Money> fetchQuotes(List<SensexOptionInstrument> chain) {
        List<Instrument> instruments = chain.stream().map(SensexOptionInstrument::instrument).toList();
        List<BrokerClient.QuoteResponse> responses = brokerClient.fetchQuotes(instruments);
        Map<Instrument, Money> quotes = new HashMap<>();
        for (BrokerClient.QuoteResponse r : responses) {
            quotes.put(r.instrument(), r.lastTradedPrice());
        }
        return quotes;
    }

    private Optional<SensexOptionInstrument> selectShortStrike(
            List<SensexOptionInstrument> chain,
            OptionType type,
            int targetPremium,
            int tolerance,
            Map<Instrument, Money> quotes) {

        SensexOptionInstrument best = null;
        BigDecimal bestDistance = null;

        for (SensexOptionInstrument opt : chain) {
            if (opt.optionType() != type) continue;
            Money ltp = quotes.get(opt.instrument());
            if (ltp == null || !ltp.isPositive()) continue;

            BigDecimal premium = ltp.amount();
            BigDecimal distance = premium.subtract(BigDecimal.valueOf(targetPremium)).abs();
            if (distance.compareTo(BigDecimal.valueOf(tolerance)) > 0) continue;

            if (best == null || distance.compareTo(bestDistance) < 0) {
                best = opt;
                bestDistance = distance;
            }
        }
        return Optional.ofNullable(best);
    }

    private Optional<SensexOptionInstrument> findByStrikeAndType(
            List<SensexOptionInstrument> chain,
            OptionType type,
            BigDecimal strike) {
        return chain.stream()
                .filter(o -> o.optionType() == type)
                .filter(o -> o.strike().amount().compareTo(strike) == 0)
                .findFirst();
    }

    private ResolvedLeg toResolvedLeg(SensexOptionInstrument opt, boolean isBuy) {
        return new ResolvedLeg(opt.instrument(), opt.strike(), opt.optionType(), isBuy);
    }
}
