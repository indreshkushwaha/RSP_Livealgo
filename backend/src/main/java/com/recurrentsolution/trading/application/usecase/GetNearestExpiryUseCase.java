package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.NearestExpiryResponse;
import com.recurrentsolution.trading.application.port.BrokerClient;
import com.recurrentsolution.trading.application.port.BrokerClient.InstrumentDetail;
import com.recurrentsolution.trading.shared.exception.EntityNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.Optional;

/**
 * Resolves the nearest upcoming expiry date for the SENSEX index from the
 * broker's instrument master (BFO exchange).
 */
@Service
public class GetNearestExpiryUseCase {

    private static final Logger log = LoggerFactory.getLogger(GetNearestExpiryUseCase.class);

    private static final String BFO_EXCHANGE = "BFO";
    private static final String SENSEX_NAME = "SENSEX";

    private final BrokerClient brokerClient;

    public GetNearestExpiryUseCase(BrokerClient brokerClient) {
        this.brokerClient = brokerClient;
    }

    public NearestExpiryResponse getNearestSensexExpiry() {
        LocalDate today = LocalDate.now();

        Optional<InstrumentDetail> nearest = brokerClient.getInstruments(BFO_EXCHANGE).stream()
                .filter(i -> SENSEX_NAME.equalsIgnoreCase(i.name()))
                .filter(i -> i.expiry() != null)
                .filter(i -> !i.expiry().isBefore(today))
                .min(Comparator.comparing(InstrumentDetail::expiry));

        InstrumentDetail instrument = nearest.orElseThrow(() ->
                new EntityNotFoundException("No upcoming SENSEX expiry found on exchange " + BFO_EXCHANGE));

        long daysToExpiry = ChronoUnit.DAYS.between(today, instrument.expiry());

        log.info("GetNearestExpiryUseCase: nearest SENSEX expiry={} daysToExpiry={}",
                instrument.expiry(), daysToExpiry);

        return NearestExpiryResponse.of(SENSEX_NAME, instrument.expiry(), daysToExpiry);
    }
}
