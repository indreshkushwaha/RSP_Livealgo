package com.recurrentsolution.trading.runtime.snapshot;

import com.recurrentsolution.trading.application.port.BrokerSessionRepository;
import com.recurrentsolution.trading.application.port.KiteTickWebSocketPort;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.common.Quote;
import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.run.RunStatus;
import com.recurrentsolution.trading.domain.session.BrokerSession;
import com.recurrentsolution.trading.runtime.market.BenchmarkIndexService;
import com.recurrentsolution.trading.runtime.market.QuoteCache;
import com.recurrentsolution.trading.runtime.orchestrator.RunCache;
import com.recurrentsolution.trading.runtime.reconciliation.ReconciliationTimestampHolder;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds {@link DashboardSnapshotDto} from in-memory runtime state.
 */
@Component
public class DashboardSnapshotBuilder {

    private final RunCache runCache;
    private final QuoteCache quoteCache;
    private final BenchmarkIndexService benchmarkIndexService;
    private final BrokerSessionRepository sessionRepository;
    private final KiteTickWebSocketPort webSocketPort;
    private final ReconciliationTimestampHolder reconciliationTimestampHolder;

    public DashboardSnapshotBuilder(
            RunCache runCache,
            QuoteCache quoteCache,
            BenchmarkIndexService benchmarkIndexService,
            BrokerSessionRepository sessionRepository,
            KiteTickWebSocketPort webSocketPort,
            ReconciliationTimestampHolder reconciliationTimestampHolder) {
        this.runCache = runCache;
        this.quoteCache = quoteCache;
        this.benchmarkIndexService = benchmarkIndexService;
        this.sessionRepository = sessionRepository;
        this.webSocketPort = webSocketPort;
        this.reconciliationTimestampHolder = reconciliationTimestampHolder;
    }

    public DashboardSnapshotDto build() {
        Money totalRealised = Money.ZERO;
        Money totalUnrealised = Money.ZERO;
        List<RunSnapshotDto> runSnapshots = new ArrayList<>();

        for (RunCache.RunSnapshot snapshot : runCache.all()) {
            var run = snapshot.run();
            Money realised = run.realisedPnl();
            Money unrealised = run.unrealisedPnl();
            totalRealised = totalRealised.add(realised);
            totalUnrealised = totalUnrealised.add(unrealised);
            runSnapshots.add(toRunSnapshot(snapshot, realised, unrealised));
        }

        boolean brokerConnected = sessionRepository.findActiveSession()
                .map(BrokerSession::isUsable)
                .orElse(false);

        List<IndexQuoteSnapshot> indices = new ArrayList<>();
        for (BenchmarkIndexService.BenchmarkEntry entry : benchmarkIndexService.getBenchmarkEntries()) {
            indices.add(toIndexSnapshot(entry));
        }

        return new DashboardSnapshotDto(
                totalRealised.amount().doubleValue(),
                totalUnrealised.amount().doubleValue(),
                totalRealised.add(totalUnrealised).amount().doubleValue(),
                runCache.size(),
                runCache.size(),
                brokerConnected,
                webSocketPort.isConnected(),
                reconciliationTimestampHolder.lastReconciliationAt(),
                runSnapshots,
                indices,
                Instant.now()
        );
    }

    private RunSnapshotDto toRunSnapshot(
            RunCache.RunSnapshot snapshot, Money realisedPnl, Money unrealisedPnl) {
        var run = snapshot.run();
        RunStatus status = run.status();
        Instant updatedAt = run.updatedAt();
        List<LegSnapshotDto> legs = snapshot.legs().stream()
                .map(this::toLegSnapshot)
                .toList();

        return new RunSnapshotDto(
                run.id().toString(),
                status,
                realisedPnl.amount().doubleValue(),
                unrealisedPnl.amount().doubleValue(),
                realisedPnl.add(unrealisedPnl).amount().doubleValue(),
                legs,
                updatedAt
        );
    }

    private LegSnapshotDto toLegSnapshot(Leg leg) {
        Double ltp = null;
        Double legPnl = leg.legPnl() != null ? leg.legPnl().amount().doubleValue() : null;

        var quoteOpt = quoteCache.get(leg.instrument());
        if (quoteOpt.isPresent()) {
            Quote quote = quoteOpt.get();
            ltp = quote.lastTradedPrice().amount().doubleValue();
            if (leg.isOpen()) {
                legPnl = leg.calculatePnl(quote.lastTradedPrice()).amount().doubleValue();
            }
        }

        Double entryPrice = leg.entryPrice() != null
                ? leg.entryPrice().amount().doubleValue()
                : null;

        return new LegSnapshotDto(
                leg.id().toString(),
                leg.instrument().tradingSymbol(),
                leg.optionType(),
                leg.strikePrice().amount().doubleValue(),
                leg.side(),
                leg.quantity(),
                entryPrice,
                ltp,
                legPnl,
                leg.status()
        );
    }

    private IndexQuoteSnapshot toIndexSnapshot(BenchmarkIndexService.BenchmarkEntry entry) {
        return quoteCache.get(entry.instrument())
                .map(quote -> new IndexQuoteSnapshot(
                        entry.label(),
                        entry.instrument().tradingSymbol(),
                        quote.lastTradedPrice().amount().doubleValue(),
                        quote.receivedAt()
                ))
                .orElse(new IndexQuoteSnapshot(
                        entry.label(),
                        entry.instrument().tradingSymbol(),
                        null,
                        null
                ));
    }
}
