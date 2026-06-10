package com.recurrentsolution.trading.runtime.orchestrator;

import com.recurrentsolution.trading.domain.strategy.Strategy;
import com.recurrentsolution.trading.domain.strategy.StrategyNames;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * StrategyRegistry — a named registry that maps {@code strategy_name} strings to
 * {@link Strategy} implementations.
 *
 * <h2>Why a registry instead of direct injection?</h2>
 * <p>A {@code Run} stores a {@code strategy_name} string in the database (e.g.
 * {@code "ShortStraddle"}). At runtime, the {@link RunOrchestrator} needs to
 * find the correct {@link Strategy} instance for that run. Spring's auto-wiring
 * only works with types, not names. This registry bridges the gap by providing a
 * name-based lookup.</p>
 *
 * <h2>Registration</h2>
 * <p>On construction, the registry receives the full list of {@link Strategy} beans
 * from Spring's context (via {@code List<Strategy>} injection). Each strategy is
 * indexed by its {@link Strategy#name()} return value. Duplicate names are rejected
 * at startup (fail-fast).</p>
 *
 * <h2>Adding a new strategy</h2>
 * <ol>
 *   <li>Create a class implementing {@link Strategy} and annotate it with
 *       {@code @Component}.</li>
 *   <li>Return a unique, stable name from {@link Strategy#name()}.</li>
 *   <li>That is all. Spring auto-detects the new bean and this registry indexes it.</li>
 * </ol>
 *
 * <h2>Architecture note</h2>
 * Runtime layer — no JPA, no broker imports. Knows only domain interfaces.
 */
@Component
public class StrategyRegistry {

    private static final Logger log = LoggerFactory.getLogger(StrategyRegistry.class);

    private final Map<String, Strategy> strategies;

    /**
     * Spring injects all {@link Strategy} beans in the application context.
     *
     * @param strategies  all available strategy implementations
     * @throws IllegalStateException if two strategies share the same name
     */
    public StrategyRegistry(List<Strategy> strategies) {
        Map<String, Strategy> map = new LinkedHashMap<>();
        for (Strategy s : strategies) {
            String name = Objects.requireNonNull(s.name(), "Strategy.name() must not return null: " + s.getClass());
            if (map.containsKey(name)) {
                throw new IllegalStateException(
                    "Duplicate strategy name '" + name + "': registered by both "
                    + map.get(name).getClass().getSimpleName()
                    + " and " + s.getClass().getSimpleName()
                );
            }
            map.put(name, s);
            log.info("StrategyRegistry: registered strategy '{}' ({})", name, s.getClass().getSimpleName());
        }
        this.strategies = Collections.unmodifiableMap(map);
    }

    /**
     * Normalizes legacy or UI-facing strategy aliases to the registered canonical name.
     */
    public String resolveName(String name) {
        return StrategyNames.resolve(name);
    }

    /**
     * Look up a strategy by name.
     *
     * @param name the strategy name (matches {@link Strategy#name()})
     * @return the strategy implementation
     * @throws IllegalArgumentException if no strategy is registered with that name
     */
    public Strategy find(String name) {
        String resolved = resolveName(name);
        Strategy s = strategies.get(resolved);
        if (s == null) {
            throw new IllegalArgumentException(
                "No strategy registered with name '" + name + "'. Available: " + strategies.keySet()
            );
        }
        return s;
    }

    /**
     * Returns true if a strategy with the given name is registered.
     * Used by {@code CreateRunUseCase} to validate the {@code strategy_name} on creation.
     */
    public boolean exists(String name) {
        return strategies.containsKey(resolveName(name));
    }

    /** Returns all registered strategy names. Useful for the UI dropdown. */
    public Set<String> availableNames() {
        return strategies.keySet();
    }
}
