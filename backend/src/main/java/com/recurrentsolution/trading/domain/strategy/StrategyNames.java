package com.recurrentsolution.trading.domain.strategy;

/**
 * Canonical runtime strategy names — must match {@link com.recurrentsolution.trading.domain.strategy.Strategy#name()}.
 *
 * <p>These are the values persisted in {@code run.strategy_name} and used by
 * {@link com.recurrentsolution.trading.runtime.orchestrator.StrategyRegistry}.</p>
 *
 * <p>For configurable strategies, the name aligns with
 * {@link com.recurrentsolution.trading.domain.strategy.config.StrategyType} where applicable.</p>
 */
public final class StrategyNames {

    public static final String PHASE_SPREAD   = "PHASE_SPREAD";
    public static final String SHORT_STRADDLE = "ShortStraddle";

    /** Legacy UI alias — never persist; kept for backward-compatible lookup only. */
    public static final String PHASE_SPREAD_LEGACY_ALIAS = "PhasedSpread";

    private StrategyNames() {}

    /**
     * Normalizes inbound or legacy names to the canonical registry name.
     */
    public static String resolve(String name) {
        if (name == null || name.isBlank()) {
            return name;
        }
        String stripped = name.strip();
        if (PHASE_SPREAD.equalsIgnoreCase(stripped)
                || PHASE_SPREAD_LEGACY_ALIAS.equalsIgnoreCase(stripped)) {
            return PHASE_SPREAD;
        }
        return stripped;
    }

    public static boolean isPhaseSpread(String name) {
        return PHASE_SPREAD.equals(resolve(name));
    }
}
