package com.recurrentsolution.trading.domain.strategy.config;

import com.recurrentsolution.trading.shared.exception.InvalidRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("PhaseSpreadConfig validation")
class PhaseSpreadConfigValidationTest {

    private PhaseSpreadConfig validConfig() {
        return PhaseSpreadConfigDefaults.platformDefault();
    }

    @Test
    @DisplayName("valid config passes validation")
    void validConfigPasses() {
        assertThatCode(() -> validConfig().validate()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("targetPremium must be positive")
    void targetPremiumMustBePositive() {
        PhaseSpreadConfig config = copyWith(validConfig(), 0, null, null, null, null, null);
        assertThatThrownBy(config::validate)
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("targetPremium");
    }

    @Test
    @DisplayName("premiumTolerance must be positive")
    void premiumToleranceMustBePositive() {
        PhaseSpreadConfig config = copyWith(validConfig(), null, 0, null, null, null, null);
        assertThatThrownBy(config::validate)
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("premiumTolerance");
    }

    @Test
    @DisplayName("hedgeDistance must be positive")
    void hedgeDistanceMustBePositive() {
        PhaseSpreadConfig config = copyWith(validConfig(), null, null, 0, null, null, null);
        assertThatThrownBy(config::validate)
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("hedgeDistance");
    }

    @Test
    @DisplayName("maxAdjustments must be positive")
    void maxAdjustmentsMustBePositive() {
        PhaseSpreadConfig config = copyWith(validConfig(), null, null, null, 0, null, null);
        assertThatThrownBy(config::validate)
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("maxAdjustments");
    }

    @Test
    @DisplayName("stoplossAmount must be positive")
    void stoplossAmountMustBePositive() {
        PhaseSpreadConfig base = validConfig();
        PhaseSpreadConfig config = new PhaseSpreadConfig(
                base.targetPremium(), base.premiumTolerance(), base.hedgeDistance(),
                base.maxAdjustments(), BigDecimal.ZERO,
                base.entryDay(), base.entryTime(), base.exitDay(), base.exitTime(),
                base.triggers(), base.finalTrigger()
        );
        assertThatThrownBy(config::validate)
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("stoplossAmount");
    }

    @Test
    @DisplayName("triggers must contain exactly maxAdjustments values")
    void triggersMustMatchMaxAdjustments() {
        PhaseSpreadConfig base = validConfig();
        PhaseSpreadConfig config = new PhaseSpreadConfig(
                base.targetPremium(), base.premiumTolerance(), base.hedgeDistance(),
                base.maxAdjustments(), base.stoplossAmount(),
                base.entryDay(), base.entryTime(), base.exitDay(), base.exitTime(),
                List.of(76, 98), base.finalTrigger()
        );
        assertThatThrownBy(config::validate)
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("triggers");
    }

    @Test
    @DisplayName("triggers count must equal maxAdjustments")
    void triggersCountMustEqualMaxAdjustments() {
        PhaseSpreadConfig config = copyWith(validConfig(), null, null, null, 3, null, null);
        assertThatThrownBy(config::validate)
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("triggers");
    }

    @Test
    @DisplayName("triggers must be strictly ascending")
    void triggersMustBeAscending() {
        PhaseSpreadConfig base = validConfig();
        PhaseSpreadConfig config = new PhaseSpreadConfig(
                base.targetPremium(), base.premiumTolerance(), base.hedgeDistance(),
                base.maxAdjustments(), base.stoplossAmount(),
                base.entryDay(), base.entryTime(), base.exitDay(), base.exitTime(),
                List.of(76, 98, 90, 134), base.finalTrigger()
        );
        assertThatThrownBy(config::validate)
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("ascending");
    }

    @Test
    @DisplayName("finalTrigger must be greater than trigger4")
    void finalTriggerMustExceedTrigger4() {
        PhaseSpreadConfig config = copyWith(validConfig(), null, null, null, null, null, 134);
        assertThatThrownBy(config::validate)
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("finalTrigger");
    }

    @Test
    @DisplayName("deepCopy produces independent triggers list")
    void deepCopyIsIndependent() {
        PhaseSpreadConfig original = validConfig();
        PhaseSpreadConfig copy = original.deepCopy();

        assertThat(copy).isEqualTo(original);
        assertThat(copy.triggers()).isNotSameAs(original.triggers());
    }

    private PhaseSpreadConfig copyWith(
            PhaseSpreadConfig base,
            Integer targetPremium,
            Integer premiumTolerance,
            Integer hedgeDistance,
            Integer maxAdjustments,
            List<Integer> triggers,
            Integer finalTrigger) {
        return new PhaseSpreadConfig(
                targetPremium != null ? targetPremium : base.targetPremium(),
                premiumTolerance != null ? premiumTolerance : base.premiumTolerance(),
                hedgeDistance != null ? hedgeDistance : base.hedgeDistance(),
                maxAdjustments != null ? maxAdjustments : base.maxAdjustments(),
                base.stoplossAmount(),
                base.entryDay(),
                base.entryTime(),
                base.exitDay(),
                base.exitTime(),
                triggers != null ? triggers : base.triggers(),
                finalTrigger != null ? finalTrigger : base.finalTrigger()
        );
    }
}
