package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.port.StrategyDefinitionRepository;
import com.recurrentsolution.trading.application.port.UserStrategyConfigRepository;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfigDefaults;
import com.recurrentsolution.trading.domain.strategy.config.StrategyDefinition;
import com.recurrentsolution.trading.domain.strategy.config.StrategyType;
import com.recurrentsolution.trading.domain.strategy.config.UserStrategyConfig;
import com.recurrentsolution.trading.shared.exception.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("GetStrategyConfigUseCase")
class GetStrategyConfigUseCaseTest {

    @Mock
    private UserStrategyConfigRepository userStrategyConfigRepository;

    @Mock
    private StrategyDefinitionRepository strategyDefinitionRepository;

    private GetStrategyConfigUseCase useCase;

    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        useCase = new GetStrategyConfigUseCase(userStrategyConfigRepository, strategyDefinitionRepository);
    }

    @Test
    @DisplayName("returns user config when override exists")
    void returnsUserConfigWhenOverrideExists() {
        PhaseSpreadConfig userConfig = new PhaseSpreadConfig(
                55, 15, 300, 4,
                PhaseSpreadConfigDefaults.platformDefault().stoplossAmount(),
                PhaseSpreadConfigDefaults.platformDefault().entryDay(),
                PhaseSpreadConfigDefaults.platformDefault().entryTime(),
                PhaseSpreadConfigDefaults.platformDefault().exitDay(),
                PhaseSpreadConfigDefaults.platformDefault().exitTime(),
                PhaseSpreadConfigDefaults.platformDefault().triggers(),
                PhaseSpreadConfigDefaults.platformDefault().finalTrigger()
        );

        when(userStrategyConfigRepository.findByUserIdAndStrategyType(userId, StrategyType.PHASE_SPREAD))
                .thenReturn(Optional.of(UserStrategyConfig.create(userId, StrategyType.PHASE_SPREAD, userConfig)));

        PhaseSpreadConfig result = useCase.getEffectiveConfig(userId, StrategyType.PHASE_SPREAD);

        assertThat(result.targetPremium()).isEqualTo(55);
    }

    @Test
    @DisplayName("falls back to system default when no user override")
    void fallsBackToSystemDefault() {
        PhaseSpreadConfig systemDefault = PhaseSpreadConfigDefaults.platformDefault();
        Instant now = Instant.now();

        when(userStrategyConfigRepository.findByUserIdAndStrategyType(userId, StrategyType.PHASE_SPREAD))
                .thenReturn(Optional.empty());
        when(strategyDefinitionRepository.findByStrategyType(StrategyType.PHASE_SPREAD))
                .thenReturn(Optional.of(new StrategyDefinition(
                        StrategyType.PHASE_SPREAD, 1L, systemDefault, now, now)));

        PhaseSpreadConfig result = useCase.getEffectiveConfig(userId, StrategyType.PHASE_SPREAD);

        assertThat(result).isEqualTo(systemDefault);
    }

    @Test
    @DisplayName("throws when system default is missing")
    void throwsWhenSystemDefaultMissing() {
        when(userStrategyConfigRepository.findByUserIdAndStrategyType(userId, StrategyType.PHASE_SPREAD))
                .thenReturn(Optional.empty());
        when(strategyDefinitionRepository.findByStrategyType(StrategyType.PHASE_SPREAD))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.getEffectiveConfig(userId, StrategyType.PHASE_SPREAD))
                .isInstanceOf(EntityNotFoundException.class);
    }
}
