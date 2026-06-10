package com.recurrentsolution.trading.runtime.market;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("OptionStrikeParser")
class OptionStrikeParserTest {

    @Test
    @DisplayName("parses SENSEX symbols with embedded expiry code")
    void parsesSensexSymbols() {
        assertThat(OptionStrikeParser.parseStrike("SENSEX2560979000CE"))
                .contains(new BigDecimal("79000"));
        assertThat(OptionStrikeParser.parseStrike("SENSEX2560978700PE"))
                .contains(new BigDecimal("78700"));
        assertThat(OptionStrikeParser.parseStrike("SENSEX2661175700CE"))
                .contains(new BigDecimal("75700"));
    }

    @Test
    @DisplayName("returns empty for non-option symbols")
    void rejectsNonOptions() {
        assertThat(OptionStrikeParser.parseStrike("SENSEX")).isEmpty();
        assertThat(OptionStrikeParser.parseStrike(null)).isEmpty();
    }
}
