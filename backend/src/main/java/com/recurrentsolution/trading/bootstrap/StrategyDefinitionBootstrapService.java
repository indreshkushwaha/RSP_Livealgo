package com.recurrentsolution.trading.bootstrap;

import com.recurrentsolution.trading.application.port.StrategyDefinitionRepository;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfigDefaults;
import com.recurrentsolution.trading.domain.strategy.config.StrategyDefinition;
import com.recurrentsolution.trading.domain.strategy.config.StrategyType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Ensures platform default strategy definitions exist on startup.
 *
 * <p>Idempotent — skips if the definition is already present (e.g. seeded by Flyway V15).</p>
 */
@Component
public class StrategyDefinitionBootstrapService implements ApplicationListener<ApplicationReadyEvent> {

    private static final Logger log = LoggerFactory.getLogger(StrategyDefinitionBootstrapService.class);

    private final StrategyDefinitionRepository strategyDefinitionRepository;

    public StrategyDefinitionBootstrapService(StrategyDefinitionRepository strategyDefinitionRepository) {
        this.strategyDefinitionRepository = strategyDefinitionRepository;
    }

    @Override
    @Transactional
    public void onApplicationEvent(ApplicationReadyEvent event) {
        if (strategyDefinitionRepository.findByStrategyType(StrategyType.PHASE_SPREAD).isPresent()) {
            log.debug("StrategyDefinitionBootstrapService: PHASE_SPREAD default already exists");
            return;
        }

        Instant now = Instant.now();
        StrategyDefinition definition = new StrategyDefinition(
                StrategyType.PHASE_SPREAD,
                PhaseSpreadConfigDefaults.VERSION,
                PhaseSpreadConfigDefaults.platformDefault(),
                now,
                now
        );
        strategyDefinitionRepository.save(definition);

        log.info("StrategyDefinitionBootstrapService: seeded PHASE_SPREAD platform default (version={})",
                PhaseSpreadConfigDefaults.VERSION);
    }
}
