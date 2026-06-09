package com.recurrentsolution.trading.domain.strategy;

import com.recurrentsolution.trading.domain.pair.PairType;

/**
 * Strategy requests rolling one CE or PE pair to new strikes.
 * Strike resolution and order placement are handled by the orchestrator.
 */
public record RollPairAction(PairType pairType) implements StrategyAction {}
