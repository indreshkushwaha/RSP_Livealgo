package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.shared.exception.InvalidRequestException;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Maps scheduled-entry failures to user-facing explanations.
 */
public final class EntryFailureMessages {

    private static final Pattern PREMIUM_TOLERANCE = Pattern.compile(
            "no (CE|PE) strike within premium tolerance of (\\d+)");
    private static final Pattern HEDGE_STRIKE = Pattern.compile(
            "no (CE|PE) hedge at strike ([\\d.]+)");
    private static final Pattern INVALID_PREFIX = Pattern.compile(
            "^Invalid value for '[^']+':\\s*");

    private EntryFailureMessages() {}

    public static String from(Throwable cause) {
        if (cause == null) {
            return "Scheduled entry failed due to an unexpected error.";
        }
        if (cause instanceof InvalidRequestException ire) {
            return fromMessage(ire.getMessage());
        }
        String msg = cause.getMessage();
        if (msg == null || msg.isBlank()) {
            return "Scheduled entry failed due to an unexpected error.";
        }
        return fromMessage(msg);
    }

    public static String fromMessage(String message) {
        if (message == null || message.isBlank()) {
            return "Scheduled entry failed due to an unexpected error.";
        }

        Matcher premium = PREMIUM_TOLERANCE.matcher(message);
        if (premium.find()) {
            String optionType = premium.group(1);
            String target = premium.group(2);
            return "No " + optionType + " option was found near ₹" + target
                    + " premium (within your tolerance). Market premiums may be too far from your"
                    + " target — adjust Target Premium or Premium Tolerance in strategy settings,"
                    + " or try again later.";
        }

        Matcher hedge = HEDGE_STRIKE.matcher(message);
        if (hedge.find()) {
            String optionType = hedge.group(1);
            String strike = hedge.group(2);
            return "No " + optionType + " hedge leg was found at strike " + strike
                    + ". Check Hedge Distance in strategy settings or verify the option chain"
                    + " for this expiry.";
        }

        if (message.contains("no SENSEX options available")) {
            return "No SENSEX options were found for this expiry. Verify the expiry date and"
                    + " that the broker session is connected.";
        }

        if (message.contains("no active broker session")
                || message.contains("Broker not connected")) {
            return "Broker is not connected. Log in to Zerodha before the scheduled entry time.";
        }

        return stripInvalidPrefix(message);
    }

    public static String brokerSessionMissing() {
        return fromMessage("Broker not connected");
    }

    private static String stripInvalidPrefix(String message) {
        return INVALID_PREFIX.matcher(message).replaceFirst("").trim();
    }
}
