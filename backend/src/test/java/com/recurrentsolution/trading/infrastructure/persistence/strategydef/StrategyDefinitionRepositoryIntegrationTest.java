package com.recurrentsolution.trading.infrastructure.persistence.strategydef;

import com.recurrentsolution.trading.application.port.StrategyDefinitionRepository;
import com.recurrentsolution.trading.application.port.UserStrategyConfigRepository;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfigDefaults;
import com.recurrentsolution.trading.domain.strategy.config.StrategyDefinition;
import com.recurrentsolution.trading.domain.strategy.config.StrategyType;
import com.recurrentsolution.trading.domain.strategy.config.UserStrategyConfig;
import com.recurrentsolution.trading.bootstrap.TradingPlatformApplication;
import com.recurrentsolution.trading.infrastructure.persistence.AbstractIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = TradingPlatformApplication.class)
@ActiveProfiles("test")
@DisplayName("Strategy configuration repository integration")
class StrategyDefinitionRepositoryIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private StrategyDefinitionRepository strategyDefinitionRepository;

    @Autowired
    private UserStrategyConfigRepository userStrategyConfigRepository;

    @Test
    @DisplayName("loads seeded PHASE_SPREAD platform default from Flyway")
    void loadsSeededPlatformDefault() {
        StrategyDefinition definition = strategyDefinitionRepository
                .findByStrategyType(StrategyType.PHASE_SPREAD)
                .orElseThrow();

        assertThat(definition.version()).isEqualTo(1L);
        assertThat(definition.config()).isEqualTo(PhaseSpreadConfigDefaults.platformDefault());
    }

    @Test
    @DisplayName("persists and retrieves user strategy config override")
    void persistsUserStrategyConfig() {
        UUID userId = UUID.randomUUID();
        PhaseSpreadConfig userConfig = new PhaseSpreadConfig(
                55,
                PhaseSpreadConfigDefaults.platformDefault().premiumTolerance(),
                PhaseSpreadConfigDefaults.platformDefault().hedgeDistance(),
                PhaseSpreadConfigDefaults.platformDefault().maxAdjustments(),
                PhaseSpreadConfigDefaults.platformDefault().stoplossAmount(),
                PhaseSpreadConfigDefaults.platformDefault().entryDay(),
                PhaseSpreadConfigDefaults.platformDefault().entryTime(),
                PhaseSpreadConfigDefaults.platformDefault().exitDay(),
                PhaseSpreadConfigDefaults.platformDefault().exitTime(),
                PhaseSpreadConfigDefaults.platformDefault().triggers(),
                PhaseSpreadConfigDefaults.platformDefault().finalTrigger()
        );

        userStrategyConfigRepository.save(
                UserStrategyConfig.create(userId, StrategyType.PHASE_SPREAD, userConfig));

        UserStrategyConfig loaded = userStrategyConfigRepository
                .findByUserIdAndStrategyType(userId, StrategyType.PHASE_SPREAD)
                .orElseThrow();

        assertThat(loaded.config().targetPremium()).isEqualTo(55);
        assertThat(loaded.updatedAt()).isBeforeOrEqualTo(Instant.now());
    }

    @Test
    @DisplayName("saves new strategy definition via repository")
    void savesStrategyDefinition() {
        StrategyDefinition definition = strategyDefinitionRepository
                .findByStrategyType(StrategyType.PHASE_SPREAD)
                .orElseThrow();

        Instant now = Instant.now();
        StrategyDefinition updated = new StrategyDefinition(
                StrategyType.PHASE_SPREAD,
                definition.version() + 1,
                definition.config(),
                definition.createdAt(),
                now
        );

        strategyDefinitionRepository.save(updated);

        StrategyDefinition reloaded = strategyDefinitionRepository
                .findByStrategyType(StrategyType.PHASE_SPREAD)
                .orElseThrow();

        assertThat(reloaded.version()).isEqualTo(2L);
        assertThat(reloaded.updatedAt()).isEqualTo(now);
    }
}
