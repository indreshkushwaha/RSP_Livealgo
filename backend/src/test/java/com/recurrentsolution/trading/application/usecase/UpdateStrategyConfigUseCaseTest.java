package com.recurrentsolution.trading.application.usecase;

import com.recurrentsolution.trading.application.dto.PhaseSpreadConfigRequest;
import com.recurrentsolution.trading.application.dto.PhaseSpreadConfigResponse;
import com.recurrentsolution.trading.application.port.UserStrategyConfigRepository;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfigDefaults;
import com.recurrentsolution.trading.domain.strategy.config.StrategyType;
import com.recurrentsolution.trading.domain.strategy.config.UserStrategyConfig;
import com.recurrentsolution.trading.shared.exception.InvalidRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("UpdateStrategyConfigUseCase")
class UpdateStrategyConfigUseCaseTest {

    @Mock
    private UserStrategyConfigRepository userStrategyConfigRepository;

    private UpdateStrategyConfigUseCase useCase;

    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        useCase = new UpdateStrategyConfigUseCase(userStrategyConfigRepository);
    }

    @Test
    @DisplayName("validates and saves user config")
    void validatesAndSavesUserConfig() {
        PhaseSpreadConfigRequest request = validRequest(55);

        PhaseSpreadConfigResponse response = useCase.updateConfig(userId, StrategyType.PHASE_SPREAD, request);

        assertThat(response.targetPremium()).isEqualTo(55);

        ArgumentCaptor<UserStrategyConfig> captor = ArgumentCaptor.forClass(UserStrategyConfig.class);
        verify(userStrategyConfigRepository).save(captor.capture());

        UserStrategyConfig saved = captor.getValue();
        assertThat(saved.userId()).isEqualTo(userId);
        assertThat(saved.strategyType()).isEqualTo(StrategyType.PHASE_SPREAD);
        assertThat(saved.config().targetPremium()).isEqualTo(55);
        assertThat(saved.updatedAt()).isNotNull();
    }

    @Test
    @DisplayName("rejects invalid trigger ordering")
    void rejectsInvalidTriggerOrdering() {
        PhaseSpreadConfigRequest request = new PhaseSpreadConfigRequest(
                55, 15, 300, 4, new BigDecimal("8000"), null,
                DayOfWeek.MONDAY, LocalTime.of(15, 0),
                DayOfWeek.WEDNESDAY, LocalTime.of(15, 15),
                List.of(76, 98, 90, 134), 150
        );

        assertThatThrownBy(() -> useCase.updateConfig(userId, StrategyType.PHASE_SPREAD, request))
                .isInstanceOf(InvalidRequestException.class);
    }

    private PhaseSpreadConfigRequest validRequest(int targetPremium) {
        PhaseSpreadConfigDefaults.platformDefault();
        return new PhaseSpreadConfigRequest(
                targetPremium, 15, 300, 4, new BigDecimal("8000"), null,
                DayOfWeek.MONDAY, LocalTime.of(15, 0),
                DayOfWeek.WEDNESDAY, LocalTime.of(15, 15),
                List.of(76, 98, 115, 134), 150
        );
    }
}
