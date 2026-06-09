package com.recurrentsolution.trading.runtime.market;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Extracts strike price from Kite option trading symbols (e.g. SENSEX2560979000CE).
 */
public final class OptionStrikeParser {

    private OptionStrikeParser() {}

    public static Optional<BigDecimal> parseStrike(String tradingSymbol) {
        if (tradingSymbol == null || tradingSymbol.isBlank()) {
            return Optional.empty();
        }
        String symbol = tradingSymbol.toUpperCase();
        if (!symbol.endsWith("CE") && !symbol.endsWith("PE")) {
            return Optional.empty();
        }
        String withoutType = symbol.substring(0, symbol.length() - 2);
        int digitStart = withoutType.length() - 1;
        while (digitStart >= 0 && Character.isDigit(withoutType.charAt(digitStart))) {
            digitStart--;
        }
        if (digitStart >= withoutType.length() - 1) {
            return Optional.empty();
        }
        try {
            return Optional.of(new BigDecimal(withoutType.substring(digitStart + 1)));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
