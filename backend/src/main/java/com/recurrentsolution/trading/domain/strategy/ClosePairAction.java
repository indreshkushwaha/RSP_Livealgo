package com.recurrentsolution.trading.domain.strategy;

import com.recurrentsolution.trading.domain.pair.PairType;

/**
 * Strategy requests final close of one CE or PE pair (square off both legs).
 */
public record ClosePairAction(PairType pairType, String reason) implements StrategyAction {}
