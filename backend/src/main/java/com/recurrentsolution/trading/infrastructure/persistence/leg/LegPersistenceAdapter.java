package com.recurrentsolution.trading.infrastructure.persistence.leg;

import com.recurrentsolution.trading.application.port.LegRepository;
import com.recurrentsolution.trading.domain.common.Instrument;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.leg.LegStatus;
import com.recurrentsolution.trading.domain.leg.OptionType;
import com.recurrentsolution.trading.domain.pair.PairRole;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class LegPersistenceAdapter implements LegRepository {

    private final LegJpaRepository legRepo;

    public LegPersistenceAdapter(LegJpaRepository legRepo) {
        this.legRepo = legRepo;
    }

    @Override @Transactional
    public Leg save(Leg leg) {
        return toDomain(legRepo.save(toEntity(leg)));
    }

    @Override @Transactional
    public List<Leg> saveAll(List<Leg> legs) {
        return legRepo.saveAll(legs.stream().map(this::toEntity).toList())
                      .stream().map(this::toDomain).toList();
    }

    @Override @Transactional(readOnly = true)
    public Optional<Leg> findById(UUID id) {
        return legRepo.findById(id).map(this::toDomain);
    }

    @Override @Transactional(readOnly = true)
    public List<Leg> findByRunIdOrderByLegNumber(UUID runId) {
        return legRepo.findByRunIdOrderByLegNumberAsc(runId).stream().map(this::toDomain).toList();
    }

    @Override @Transactional(readOnly = true)
    public List<Leg> findByStatus(LegStatus status) {
        return legRepo.findByStatus(status.name()).stream().map(this::toDomain).toList();
    }

    // ── Mapping ──────────────────────────────────────────────────────────

    private LegJpaEntity toEntity(Leg l) {
        LegJpaEntity e = new LegJpaEntity();
        e.setId(l.id());
        e.setRunId(l.runId());
        e.setLegNumber(l.legNumber());
        e.setInstrumentToken(l.instrument().token());
        e.setTradingSymbol(l.instrument().tradingSymbol());
        e.setExchange(l.instrument().exchange());
        e.setOptionType(l.optionType().name());
        e.setStrikePrice(l.strikePrice());
        e.setExpiryDate(l.expiryDate());
        e.setPairId(l.pairId());
        e.setPairRole(l.pairRole() != null ? l.pairRole().name() : null);
        e.setSide(l.side());
        e.setQuantity(l.quantity());
        e.setStatus(l.status().name());
        e.setEntryOrderId(l.entryOrderId());
        e.setEntryPrice(l.entryPrice());
        e.setEntryAt(l.entryAt());
        e.setExitOrderId(l.exitOrderId());
        e.setExitPrice(l.exitPrice());
        e.setExitAt(l.exitAt());
        e.setLegPnl(l.legPnl());
        e.setCreatedAt(l.createdAt());
        e.setUpdatedAt(l.updatedAt());
        return e;
    }

    private Leg toDomain(LegJpaEntity e) {
        Instrument instrument = Instrument.of(e.getInstrumentToken(), e.getTradingSymbol(), e.getExchange());
        Money strikePrice     = e.getStrikePrice() != null ? e.getStrikePrice() : Money.ZERO;
        PairRole pairRole = e.getPairRole() != null ? PairRole.valueOf(e.getPairRole()) : null;
        return Leg.reconstitute(
            e.getId(), e.getRunId(), e.getLegNumber(),
            instrument,
            OptionType.valueOf(e.getOptionType()),
            e.getSide(), e.getQuantity(), strikePrice, e.getExpiryDate(),
            e.getPairId(), pairRole,
            LegStatus.valueOf(e.getStatus()),
            e.getEntryOrderId(), e.getEntryPrice(), e.getEntryAt(),
            e.getExitOrderId(),  e.getExitPrice(),  e.getExitAt(),
            e.getLegPnl(), e.getCreatedAt(), e.getUpdatedAt()
        );
    }
}
