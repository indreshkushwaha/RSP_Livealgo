package com.recurrentsolution.trading.application.port;

import com.recurrentsolution.trading.domain.pair.OptionPair;
import com.recurrentsolution.trading.domain.pair.PairType;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OptionPairRepository {

    OptionPair save(OptionPair pair);

    List<OptionPair> saveAll(List<OptionPair> pairs);

    List<OptionPair> findByRunId(UUID runId);

    Optional<OptionPair> findByRunIdAndType(UUID runId, PairType type);
}
