package com.recurrentsolution.trading.interfaces.rest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.recurrentsolution.trading.application.dto.PhaseSpreadConfigRequest;
import com.recurrentsolution.trading.application.dto.PhaseSpreadConfigResponse;
import com.recurrentsolution.trading.application.usecase.GetStrategyConfigUseCase;
import com.recurrentsolution.trading.application.usecase.UpdateStrategyConfigUseCase;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfigDefaults;
import com.recurrentsolution.trading.domain.strategy.config.StrategyType;
import com.recurrentsolution.trading.infrastructure.security.AuthenticatedUserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
@DisplayName("StrategyController")
class StrategyControllerTest {

    @Mock
    private GetStrategyConfigUseCase getStrategyConfigUseCase;

    @Mock
    private UpdateStrategyConfigUseCase updateStrategyConfigUseCase;

    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final UUID userId = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @BeforeEach
    void setUp() {
        StrategyController controller = new StrategyController(getStrategyConfigUseCase, updateStrategyConfigUseCase);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        authenticateUser();
    }

    @Test
    @DisplayName("GET /v1/strategies/PHASE_SPREAD/config returns effective config")
    void getConfigReturnsEffectiveConfig() throws Exception {
        when(getStrategyConfigUseCase.getEffectiveConfig(userId, StrategyType.PHASE_SPREAD))
                .thenReturn(PhaseSpreadConfigDefaults.platformDefault());

        mockMvc.perform(get("/v1/strategies/PHASE_SPREAD/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetPremium").value(50))
                .andExpect(jsonPath("$.triggers[0]").value(76))
                .andExpect(jsonPath("$.finalTrigger").value(150));
    }

    @Test
    @DisplayName("PUT /v1/strategies/PHASE_SPREAD/config updates user config")
    void updateConfigReturnsUpdatedConfig() throws Exception {
        PhaseSpreadConfigRequest request = new PhaseSpreadConfigRequest(
                55, 15, 300, 4, new BigDecimal("8000"), null,
                DayOfWeek.MONDAY, LocalTime.of(15, 0),
                DayOfWeek.WEDNESDAY, LocalTime.of(15, 15),
                List.of(76, 98, 115, 134), 150
        );

        PhaseSpreadConfigResponse response = PhaseSpreadConfigResponse.from(request.toDomain());

        when(updateStrategyConfigUseCase.updateConfig(eq(userId), eq(StrategyType.PHASE_SPREAD), any()))
                .thenReturn(response);

        mockMvc.perform(put("/v1/strategies/PHASE_SPREAD/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetPremium").value(55))
                .andExpect(jsonPath("$.stoplossAmount").value(8000));
    }

    private void authenticateUser() {
        AuthenticatedUserPrincipal principal = new AuthenticatedUserPrincipal(
                userId.toString(), "test@example.com", "Test User"
        );
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(principal, null, List.of());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
