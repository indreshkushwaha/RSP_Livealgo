package com.recurrentsolution.trading.infrastructure.network;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Resolves the public outbound IP (what Kite sees) and local non-loopback addresses.
 */
@Component
public class ServerIpResolver {

    private static final Logger log = LoggerFactory.getLogger(ServerIpResolver.class);

    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(4);
    private static final Duration CACHE_TTL = Duration.ofMinutes(5);

    private static final List<URI> PUBLIC_IP_PROVIDERS = List.of(
            URI.create("https://api.ipify.org"),
            URI.create("https://ifconfig.me/ip")
    );

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(HTTP_TIMEOUT)
            .build();

    private volatile CachedPublicIp cachedPublicIp = CachedPublicIp.empty();

    public Optional<String> resolvePublicIp() {
        CachedPublicIp cached = cachedPublicIp;
        if (cached.isValid()) {
            return Optional.ofNullable(cached.value());
        }

        synchronized (this) {
            cached = cachedPublicIp;
            if (cached.isValid()) {
                return Optional.ofNullable(cached.value());
            }

            String resolved = fetchPublicIpFromProviders();
            cachedPublicIp = new CachedPublicIp(resolved, Instant.now());
            return Optional.ofNullable(resolved);
        }
    }

    public List<String> resolveLocalIps() {
        List<String> ips = new ArrayList<>();
        try {
            for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nic.isUp() || nic.isLoopback()) {
                    continue;
                }
                for (InetAddress address : Collections.list(nic.getInetAddresses())) {
                    if (address instanceof Inet4Address inet4 && !inet4.isLoopbackAddress()) {
                        ips.add(inet4.getHostAddress());
                    }
                }
            }
        } catch (Exception e) {
            log.warn("ServerIpResolver: failed to enumerate local network interfaces — {}", e.getMessage());
        }
        return List.copyOf(ips);
    }

    private String fetchPublicIpFromProviders() {
        for (URI provider : PUBLIC_IP_PROVIDERS) {
            try {
                HttpRequest request = HttpRequest.newBuilder(provider)
                        .timeout(HTTP_TIMEOUT)
                        .GET()
                        .build();
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200) {
                    String ip = response.body().trim();
                    if (!ip.isBlank()) {
                        log.debug("ServerIpResolver: public IP resolved via {} → {}", provider, ip);
                        return ip;
                    }
                }
            } catch (Exception e) {
                log.debug("ServerIpResolver: public IP lookup failed for {} — {}", provider, e.getMessage());
            }
        }
        log.warn("ServerIpResolver: could not resolve public IP from external providers");
        return null;
    }

    private record CachedPublicIp(String value, Instant fetchedAt) {
        static CachedPublicIp empty() {
            return new CachedPublicIp(null, Instant.EPOCH);
        }

        boolean isValid() {
            return value != null && fetchedAt.plus(CACHE_TTL).isAfter(Instant.now());
        }
    }
}
