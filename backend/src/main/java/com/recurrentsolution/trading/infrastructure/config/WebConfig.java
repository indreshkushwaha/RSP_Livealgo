package com.recurrentsolution.trading.infrastructure.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Spring MVC configuration — CORS rules for REST API.
 *
 * Separated from {@link WebSocketConfig} to avoid a Java generics erasure
 * conflict between {@code WebMvcConfigurer.configureMessageConverters} and
 * {@code WebSocketMessageBrokerConfigurer.configureMessageConverters}.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Value("${spring.websocket.allowed-origins:http://localhost:5173,http://localhost:3000}")
    private String[] allowedOrigins;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins(allowedOrigins)
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
