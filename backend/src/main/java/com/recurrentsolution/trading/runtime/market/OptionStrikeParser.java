package com.recurrentsolution.trading.runtime.market;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Extracts strike price from Kite option trading symbols when the broker master
 * does not supply {@code strike} directly.
 *
 * <p>BSE SENSEX format: {@code SENSEX} + 5-digit expiry code (YYMDD) + strike + CE/PE.
 * Example: {@code SENSEX2661175700CE} → expiry {@code 26611}, strike {@code 75700}.</p>
 */
public final class OptionStrikeParser {

    private static final String SENSEX_PREFIX = "SENSEX";
    /** YY + M + DD encoded as five digits after the SENSEX prefix. */
    private static final int SENSEX_EXPIRY_CODE_LENGTH = 5;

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

        if (withoutType.startsWith(SENSEX_PREFIX)) {
            int strikeStart = SENSEX_PREFIX.length() + SENSEX_EXPIRY_CODE_LENGTH;
            if (withoutType.length() > strikeStart) {
                return parseDecimal(withoutType.substring(strikeStart));
            }
            return Optional.empty();
        }

        int digitStart = withoutType.length() - 1;
        while (digitStart >= 0 && Character.isDigit(withoutType.charAt(digitStart))) {
            digitStart--;
        }
        if (digitStart >= withoutType.length() - 1) {
            return Optional.empty();
        }
        return parseDecimal(withoutType.substring(digitStart + 1));
    }

    private static Optional<BigDecimal> parseDecimal(String value) {
        try {
            return Optional.of(new BigDecimal(value));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
