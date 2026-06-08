package com.recurrentsolution.trading.application.port;

import com.recurrentsolution.trading.application.port.BrokerClient.SessionCredentials;

/**
 * BrokerAuthenticationPort — OAuth operations for broker login flows.
 *
 * <p>Isolates Zerodha SDK usage from the application layer. Implementations live in
 * {@code infrastructure.broker}.</p>
 */
public interface BrokerAuthenticationPort {

    /**
     * Build the Zerodha Kite login URL for the given API key.
     *
     * @param apiKey the user's Kite API key
     * @return URL to redirect the user to for authentication
     */
    String generateLoginUrl(String apiKey);

    /**
     * Exchange a one-time {@code request_token} for session credentials.
     *
     * <p><strong>Must not be called inside a database transaction.</strong></p>
     *
     * @param apiKey       the user's Kite API key
     * @param apiSecret    the user's Kite API secret
     * @param requestToken the token from the OAuth redirect
     * @return session credentials including access token and expiry
     */
    SessionCredentials exchangeRequestToken(String apiKey, String apiSecret, String requestToken);
}
