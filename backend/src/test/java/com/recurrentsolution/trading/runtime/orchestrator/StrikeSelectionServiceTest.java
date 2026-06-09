package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.application.port.BrokerClient;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.leg.OptionType;
import com.recurrentsolution.trading.domain.strategy.SpreadLegSelection;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import com.recurrentsolution.trading.runtime.market.SensexOptionInstrument;
import com.recurrentsolution.trading.shared.exception.InvalidRequestException;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("StrikeSelectionService")
class StrikeSelectionServiceTest {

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
    @DisplayName("selects shorts by closest premium within tolerance and derives hedge strikes")
    void selectsSpreadLegs() {
        List<SensexOptionInstrument> chain = List.of(
                opt(78001, "SENSEX2560978000CE", 78000, OptionType.CE),
                opt(79001, "SENSEX2560979000CE", 79000, OptionType.CE),
                opt(79301, "SENSEX2560979300CE", 79300, OptionType.CE),
                opt(78002, "SENSEX2560978000PE", 78000, OptionType.PE),
                opt(79002, "SENSEX2560979000PE", 79000, OptionType.PE),
                opt(78702, "SENSEX2560978700PE", 78700, OptionType.PE)
        );

        when(brokerClient.fetchQuotes(anyList())).thenAnswer(inv -> {
            List<Instrument> instruments = inv.getArgument(0);
            return instruments.stream()
                    .map(i -> {
                        Money ltp = ltpFor(i.tradingSymbol());
                        return new BrokerClient.QuoteResponse(i, ltp, ltp, ltp);
                    })
                    .toList();
        });

        SpreadLegSelection selection = service.selectSpread(CONFIG, chain);

        assertThat(selection.shortCe().strike().amount()).isEqualByComparingTo("79000");
        assertThat(selection.shortPe().strike().amount()).isEqualByComparingTo("79000");
        assertThat(selection.longCe().strike().amount()).isEqualByComparingTo("79300");
        assertThat(selection.longPe().strike().amount()).isEqualByComparingTo("78700");
        assertThat(selection.shortCe().isBuy()).isFalse();
        assertThat(selection.longCe().isBuy()).isTrue();
    }

    @Test
    @DisplayName("throws when no short strike within premium tolerance")
    void throwsWhenNoMatch() {
        List<SensexOptionInstrument> chain = List.of(
                opt(79001, "SENSEX2560979000CE", 79000, OptionType.CE),
                opt(79002, "SENSEX2560979000PE", 79000, OptionType.PE)
        );

        when(brokerClient.fetchQuotes(anyList())).thenAnswer(inv -> {
            List<Instrument> instruments = inv.getArgument(0);
            return instruments.stream()
                    .map(i -> new BrokerClient.QuoteResponse(i, Money.of("200"), Money.ZERO, Money.ZERO))
                    .toList();
        });

        assertThatThrownBy(() -> service.selectSpread(CONFIG, chain))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("shortCe");
    }

    @Test
    @DisplayName("throws when hedge instrument missing")
    void throwsWhenHedgeMissing() {
        List<SensexOptionInstrument> chain = List.of(
                opt(79001, "SENSEX2560979000CE", 79000, OptionType.CE),
                opt(79002, "SENSEX2560979000PE", 79000, OptionType.PE)
        );

        when(brokerClient.fetchQuotes(anyList())).thenAnswer(inv -> {
            List<Instrument> instruments = inv.getArgument(0);
            return instruments.stream()
                    .map(i -> new BrokerClient.QuoteResponse(i, Money.of("50"), Money.ZERO, Money.ZERO))
                    .toList();
        });

        assertThatThrownBy(() -> service.selectSpread(CONFIG, chain))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("longCe");
    }

    private static SensexOptionInstrument opt(long token, String symbol, int strike, OptionType type) {
        Instrument instrument = Instrument.of(token, symbol, "BFO");
        return new SensexOptionInstrument(instrument, Money.of(strike), type);
    }

    private static Money ltpFor(String symbol) {
        if (symbol.contains("79000")) return Money.of("48");
        return Money.of("100");
    }
}
