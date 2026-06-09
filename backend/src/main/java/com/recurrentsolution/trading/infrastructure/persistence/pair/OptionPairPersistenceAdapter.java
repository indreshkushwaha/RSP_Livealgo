package com.recurrentsolution.trading.infrastructure.persistence.pair;

import com.recurrentsolution.trading.application.port.OptionPairRepository;
import com.recurrentsolution.trading.domain.pair.OptionPair;
import com.recurrentsolution.trading.domain.pair.PairStatus;
import com.recurrentsolution.trading.domain.pair.PairType;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class OptionPairPersistenceAdapter implements OptionPairRepository {

    private final OptionPairJpaRepository jpaRepo;

    public OptionPairPersistenceAdapter(OptionPairJpaRepository jpaRepo) {
        this.jpaRepo = jpaRepo;
    }

    @Override
    @Transactional
    public OptionPair save(OptionPair pair) {
        return toDomain(jpaRepo.save(toEntity(pair)));
    }

    @Override
    @Transactional
    public List<OptionPair> saveAll(List<OptionPair> pairs) {
        return jpaRepo.saveAll(pairs.stream().map(this::toEntity).toList())
                .stream().map(this::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionPair> findByRunId(UUID runId) {
        return jpaRepo.findByRunId(runId).stream().map(this::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OptionPair> findByRunIdAndType(UUID runId, PairType type) {
        return jpaRepo.findByRunIdAndPairType(runId, type.name()).map(this::toDomain);
    }

    private OptionPairJpaEntity toEntity(OptionPair p) {
        OptionPairJpaEntity e = new OptionPairJpaEntity();
        e.setId(p.id());
        e.setRunId(p.runId());
        e.setPairType(p.pairType().name());
        e.setStatus(p.status().name());
        e.setPhase(p.phase());
        e.setShortLegId(p.shortLegId());
        e.setLongLegId(p.longLegId());
        e.setCreatedAt(p.createdAt());
        e.setUpdatedAt(p.updatedAt());
        return e;
    }

    private OptionPair toDomain(OptionPairJpaEntity e) {
        return OptionPair.reconstitute(
                e.getId(),
                e.getRunId(),
                PairType.valueOf(e.getPairType()),
                PairStatus.valueOf(e.getStatus()),
                e.getPhase(),
                e.getShortLegId(),
                e.getLongLegId(),
                e.getCreatedAt(),
                e.getUpdatedAt()
        );
    }
}
