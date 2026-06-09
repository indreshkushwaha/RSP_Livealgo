package com.recurrentsolution.trading.runtime.market;

import com.recurrentsolution.trading.application.port.BrokerClient;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.leg.OptionType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Loads and filters SENSEX option contracts from the broker instrument master.
 */
@Service
public class InstrumentMasterService {

    private static final Logger log = LoggerFactory.getLogger(InstrumentMasterService.class);
    private static final String EXCHANGE = "BFO";
    private static final String UNDERLYING = "SENSEX";

    private final BrokerClient brokerClient;

    private LocalDate cachedExpiry;
    private List<SensexOptionInstrument> cachedChain;

    public InstrumentMasterService(BrokerClient brokerClient) {
        this.brokerClient = brokerClient;
    }

    /**
     * Returns CE/PE SENSEX options for the given expiry. Cached per expiry for the poll cycle.
     */
    public List<SensexOptionInstrument> loadSensexOptions(LocalDate expiryDate) {
        Objects.requireNonNull(expiryDate, "expiryDate");
        if (expiryDate.equals(cachedExpiry) && cachedChain != null) {
            return cachedChain;
        }

        log.info("InstrumentMasterService: loading SENSEX options for expiry={}", expiryDate);
        List<BrokerClient.InstrumentDetail> raw = brokerClient.getInstruments(EXCHANGE);
        List<SensexOptionInstrument> chain = new ArrayList<>();

        for (BrokerClient.InstrumentDetail detail : raw) {
            if (!UNDERLYING.equalsIgnoreCase(detail.name())) continue;
            if (!expiryDate.equals(detail.expiry())) continue;
            String type = detail.instrumentType();
            if (!"CE".equals(type) && !"PE".equals(type)) continue;

            var strikeOpt = OptionStrikeParser.parseStrike(detail.tradingSymbol());
            if (strikeOpt.isEmpty()) {
                log.warn("InstrumentMasterService: could not parse strike from symbol={}", detail.tradingSymbol());
                continue;
            }

            Instrument instrument = Instrument.of(detail.instrumentToken(), detail.tradingSymbol(), detail.exchange());
            chain.add(new SensexOptionInstrument(
                    instrument,
                    Money.of(strikeOpt.get()),
                    OptionType.valueOf(type)
            ));
        }

        log.info("InstrumentMasterService: loaded {} SENSEX option(s) for expiry={}", chain.size(), expiryDate);
        cachedExpiry = expiryDate;
        cachedChain = List.copyOf(chain);
        return cachedChain;
    }

    /** Clears the in-memory cache (useful for tests). */
    public void clearCache() {
        cachedExpiry = null;
        cachedChain = null;
    }
}
