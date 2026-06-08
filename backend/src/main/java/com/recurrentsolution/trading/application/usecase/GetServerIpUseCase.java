package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.ServerIpResponse;
import com.recurrentsolution.trading.infrastructure.network.ServerIpResolver;
import org.springframework.stereotype.Service;

/**
 * Returns server IP addresses for Zerodha Kite developer console whitelisting.
 */
@Service
public class GetServerIpUseCase {

    private final ServerIpResolver serverIpResolver;

    public GetServerIpUseCase(ServerIpResolver serverIpResolver) {
        this.serverIpResolver = serverIpResolver;
    }

    public ServerIpResponse execute() {
        return new ServerIpResponse(
                serverIpResolver.resolvePublicIp().orElse(null),
                serverIpResolver.resolveLocalIps()
        );
    }
}
