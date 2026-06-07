package com.recurrentsolution.trading.infrastructure.persistence.converter;

import com.recurrentsolution.trading.domain.common.Money;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.math.BigDecimal;

/**
 * MoneyConverter — JPA AttributeConverter between {@link Money} and {@code NUMERIC} columns.
 *
 * <p>{@code autoApply = false} means the converter must be declared explicitly on each
 * field with {@code @Convert(converter = MoneyConverter.class)}.
 * This is intentional: it makes the mapping visible at the call site,
 * rather than silently converting every BigDecimal in the application.</p>
 */
@Converter(autoApply = false)
public class MoneyConverter implements AttributeConverter<Money, BigDecimal> {

    @Override
    public BigDecimal convertToDatabaseColumn(Money money) {
        return money == null ? null : money.amount();
    }

    @Override
    public Money convertToEntityAttribute(BigDecimal dbValue) {
        return dbValue == null ? null : Money.of(dbValue);
    }
}
