package com.recurrentsolution.trading.infrastructure.persistence.converter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.recurrentsolution.trading.domain.strategy.config.PhaseSpreadConfig;

/**
 * Serialises/deserialises {@link PhaseSpreadConfig} for JSONB persistence.
 *
 * <p>Used by persistence adapters — not registered as a JPA {@code @Converter},
 * because Hibernate 6 JSONB mapping works reliably on plain {@code String} fields
 * annotated with {@code @JdbcTypeCode(SqlTypes.JSON)}.</p>
 */
public final class PhaseSpreadConfigConverter {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private PhaseSpreadConfigConverter() {}

    public static String toJson(PhaseSpreadConfig config) {
        if (config == null) {
            return null;
        }
        try {
            return MAPPER.writeValueAsString(PhaseSpreadConfigJson.fromDomain(config));
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Failed to serialise PhaseSpreadConfig", e);
        }
    }

    public static PhaseSpreadConfig fromJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            PhaseSpreadConfigJson dto = MAPPER.readValue(json, PhaseSpreadConfigJson.class);
            return dto.toDomain();
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Failed to deserialise PhaseSpreadConfig", e);
        }
    }
}
