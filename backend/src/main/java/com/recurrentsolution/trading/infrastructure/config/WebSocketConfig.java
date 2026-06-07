package com.recurrentsolution.trading.infrastructure.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * STOMP over WebSocket configuration.
 *
 * Separated from {@link WebConfig} (which implements {@code WebMvcConfigurer})
 * to avoid a Java generics erasure conflict between the two interfaces.
 *
 * <h2>Topics used</h2>
 * <ul>
 *   <li>{@code /topic/dashboard}   — system-wide snapshot (P&L, active run count)</li>
 *   <li>{@code /topic/run/{id}}    — per-run live snapshot</li>
 * </ul>
 *
 * <h2>SockJS fallback</h2>
 * SockJS provides HTTP long-polling fallback for clients behind proxies that
 * block WebSocket upgrades (common in corporate networks, some mobile carriers).
 *
 * <h2>In-memory broker</h2>
 * Using Spring's simple in-memory broker for now.
 * Phase 25 (Observability/Production) will evaluate Redis pub/sub if multi-instance
 * deployment is needed.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    @Value("${spring.websocket.allowed-origins:http://localhost:5173,http://localhost:3000}")
    private String[] allowedOrigins;

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .setAllowedOrigins(allowedOrigins)
                .withSockJS();
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
        registry.setApplicationDestinationPrefixes("/app");
    }
}
