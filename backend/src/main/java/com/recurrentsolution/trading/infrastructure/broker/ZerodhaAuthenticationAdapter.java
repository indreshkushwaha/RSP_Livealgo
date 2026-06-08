package com.recurrentsolution.trading.infrastructure.broker;

import com.recurrentsolution.trading.application.port.BrokerAuthenticationPort;
import com.recurrentsolution.trading.application.port.BrokerClient;
import com.recurrentsolution.trading.shared.exception.BrokerException;
import com.zerodhatech.kiteconnect.KiteConnect;
import com.zerodhatech.kiteconnect.kitehttp.exceptions.KiteException;
import com.zerodhatech.models.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * ZerodhaAuthenticationAdapter — Kite OAuth operations behind {@link BrokerAuthenticationPort}.
 *
 * <p>This is the only class (besides {@link KiteBrokerClient} and {@link KiteWebSocketAdapter})
 * that imports {@code com.zerodhatech.*} for authentication flows.</p>
 */
@Component
public class ZerodhaAuthenticationAdapter implements BrokerAuthenticationPort {

    private static final Logger log = LoggerFactory.getLogger(ZerodhaAuthenticationAdapter.class);

    @Override
    public String generateLoginUrl(String apiKey) {
        try {
            KiteConnect kite = new KiteConnect(apiKey);
            String loginUrl = kite.getLoginURL();
            log.debug("ZerodhaAuthenticationAdapter: generated login URL for apiKey prefix={}",
                    safePrefix(apiKey));
            return loginUrl;
        } catch (Exception e) {
            throw new BrokerException("Failed to generate Kite login URL: " + e.getMessage(), e, false);
        }
    }

    @Override
    public BrokerClient.SessionCredentials exchangeRequestToken(
            String apiKey,
            String apiSecret,
            String requestToken) {

        log.info("ZerodhaAuthenticationAdapter: exchanging request_token for apiKey prefix={}",
                safePrefix(apiKey));

        String trimmedToken = requestToken == null ? "" : requestToken.trim();
        String trimmedSecret = apiSecret == null ? "" : apiSecret.trim();

        KiteConnect kite = new KiteConnect(apiKey.trim());

        try {
            User user = kite.generateSession(trimmedToken, trimmedSecret);
            Instant expiry = computeTokenExpiry();

            log.info("ZerodhaAuthenticationAdapter: session created for brokerAccountId={}", user.userId);

            return new BrokerClient.SessionCredentials(
                user.accessToken,
                user.publicToken,
                user.userId,
                user.userName,
                expiry
            );
        } catch (KiteException e) {
            log.warn("ZerodhaAuthenticationAdapter: session exchange failed [code={}] message={}",
                    e.code, e.message);
            throw new BrokerException(
                "Kite rejected session generation [code=" + e.code + "]: " + e.message
                    + ". Verify API key/secret, redirect URL in Kite app, and that the request_token has not already been used.",
                e, false);
        } catch (IOException e) {
            throw new BrokerException("Network error during session generation", e, true);
        } catch (Exception e) {
            throw new BrokerException(
                "Unexpected error generating session: " + e.getMessage(),
                e, false);
        }
    }

    /** Kite tokens expire at 06:00 IST the next calendar day. */
    private static Instant computeTokenExpiry() {
        ZoneId ist = ZoneId.of("Asia/Kolkata");
        LocalDate tomorrow = LocalDate.now(ist).plusDays(1);
        return tomorrow.atTime(6, 0).atZone(ist).toInstant();
    }

    private static String safePrefix(String s) {
        if (s == null || s.length() < 4) return "***";
        return s.substring(0, 4) + "***";
    }
}
