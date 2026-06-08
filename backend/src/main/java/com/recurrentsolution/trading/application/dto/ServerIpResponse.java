package com.recurrentsolution.trading.application.dto;

import java.util.List;

/**
 * Outbound and local IP addresses of this server — for Zerodha Kite app IP whitelisting.
 */
public record ServerIpResponse(
        String publicIp,
        List<String> localIps
) {}
