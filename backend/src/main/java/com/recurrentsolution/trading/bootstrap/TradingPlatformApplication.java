package com.recurrentsolution.trading.bootstrap;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Application entry point.
 *
 * Placement rationale:
 *   - Lives in `bootstrap` package, NOT in the domain/application/infrastructure layers.
 *   - This prevents accidental coupling of framework wiring into business logic.
 *   - @ConfigurationPropertiesScan ensures type-safe config beans are registered.
 *   - @EnableScheduling activates the reconciliation and snapshot schedulers we'll add later.
 */
@SpringBootApplication(scanBasePackages = "com.recurrentsolution.trading")
@ConfigurationPropertiesScan("com.recurrentsolution.trading")
@EnableScheduling
public class TradingPlatformApplication {

    public static void main(String[] args) {
        SpringApplication.run(TradingPlatformApplication.class, args);
    }
}
