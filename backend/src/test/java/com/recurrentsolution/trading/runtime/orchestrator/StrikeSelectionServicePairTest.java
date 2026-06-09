package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.application.port.BrokerClient;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.leg.OptionType;
import com.recurrentsolution.trading.domain.strategy.PairLegSelection;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import com.recurrentsolution.trading.runtime.market.SensexOptionInstrument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("StrikeSelectionService pair selection")
class StrikeSelectionServicePairTest {

    @Mock
    private BrokerClient brokerClient;

    private StrikeSelectionService service;

    private static final PhaseSpreadConfig CONFIG = new PhaseSpreadConfig(
            50, 15, 300, 4, new BigDecimal("10000"),
            DayOfWeek.MONDAY, LocalTime.of(15, 0),
            DayOfWeek.WEDNESDAY, LocalTime.of(15, 15),
            List.of(76, 98, 115, 134), 150
    );

    @BeforeEach
    void setUp() {
        service = new StrikeSelectionService(brokerClient);
    }

    @Test
    @DisplayName("selectCePair returns short and long CE legs")
    void selectCePair() {
        List<SensexOptionInstrument> chain = List.of(
                opt(79001, "SENSEX2560979000CE", 79000, OptionType.CE),
                opt(79301, "SENSEX2560979300CE", 79300, OptionType.CE)
        );

        when(brokerClient.fetchQuotes(anyList())).thenAnswer(inv -> {
            List<Instrument> instruments = inv.getArgument(0);
            return instruments.stream()
                    .map(i -> new BrokerClient.QuoteResponse(i, Money.of("48"), Money.ZERO, Money.ZERO))
                    .toList();
        });

        PairLegSelection selection = service.selectCePair(CONFIG, chain);

        assertThat(selection.shortLeg().strike().amount()).isEqualByComparingTo("79000");
        assertThat(selection.longLeg().strike().amount()).isEqualByComparingTo("79300");
        assertThat(selection.shortLeg().isBuy()).isFalse();
        assertThat(selection.longLeg().isBuy()).isTrue();
    }

    @Test
    @DisplayName("selectPePair returns short and long PE legs")
    void selectPePair() {
        List<SensexOptionInstrument> chain = List.of(
                opt(79002, "SENSEX2560979000PE", 79000, OptionType.PE),
                opt(78702, "SENSEX2560978700PE", 78700, OptionType.PE)
        );

        when(brokerClient.fetchQuotes(anyList())).thenAnswer(inv -> {
            List<Instrument> instruments = inv.getArgument(0);
            return instruments.stream()
                    .map(i -> new BrokerClient.QuoteResponse(i, Money.of("48"), Money.ZERO, Money.ZERO))
                    .toList();
        });

        PairLegSelection selection = service.selectPePair(CONFIG, chain);

        assertThat(selection.shortLeg().strike().amount()).isEqualByComparingTo("79000");
        assertThat(selection.longLeg().strike().amount()).isEqualByComparingTo("78700");
    }

    private static SensexOptionInstrument opt(long token, String symbol, int strike, OptionType type) {
        return new SensexOptionInstrument(
                Instrument.of(token, symbol, "BFO"), Money.of(strike), type);
    }
}
