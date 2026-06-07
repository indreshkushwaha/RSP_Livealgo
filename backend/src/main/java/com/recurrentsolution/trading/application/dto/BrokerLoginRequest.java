package com.recurrentsolution.trading.application.dto;

/**
 * BrokerLoginRequest — the Kite request_token received from the OAuth redirect.
 *
 * <p>After the user logs in on Kite's website, Kite redirects to our callback URL
 * with {@code ?request_token=XXX&status=success}. The frontend captures this and
 * calls {@code POST /v1/broker/login} with this request body.</p>
 *
 * @param apiKey       the Kite API key registered for this application
 * @param requestToken the one-time token from the OAuth redirect
 */
public record BrokerLoginRequest(String apiKey, String requestToken) {
    public BrokerLoginRequest {
        if (apiKey == null || apiKey.isBlank())
            throw new IllegalArgumentException("apiKey must not be blank");
        if (requestToken == null || requestToken.isBlank())
            throw new IllegalArgumentException("requestToken must not be blank");
    }
}
