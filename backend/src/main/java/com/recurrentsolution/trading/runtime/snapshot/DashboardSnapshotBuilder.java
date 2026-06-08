package com.recurrentsolution.trading.runtime.snapshot;

import com.recurrentsolution.trading.application.port.BrokerSessionRepository;
import com.recurrentsolution.trading.application.port.KiteTickWebSocketPort;
import com.recurrentsolution.trading.domain.common.Money;
import com.recurrentsolution.trading.domain.common.Quote;
import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.session.BrokerSession;
import com.recurrentsolution.trading.runtime.market.BenchmarkIndexService;
import com.recurrentsolution.trading.runtime.market.QuoteCache;
import com.recurrentsolution.trading.runtime.orchestrator.RunCache;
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

    public DashboardSnapshotBuilder(
            RunCache runCache,
            QuoteCache quoteCache,
            BenchmarkIndexService benchmarkIndexService,
            BrokerSessionRepository sessionRepository,
            KiteTickWebSocketPort webSocketPort) {
        this.runCache = runCache;
        this.quoteCache = quoteCache;
        this.benchmarkIndexService = benchmarkIndexService;
        this.sessionRepository = sessionRepository;
        this.webSocketPort = webSocketPort;
    }

    public DashboardSnapshotDto build() {
        Money totalRealised = Money.ZERO;
        Money totalUnrealised = Money.ZERO;
        List<RunSnapshotDto> runSnapshots = new ArrayList<>();

        for (RunCache.RunSnapshot snapshot : runCache.all()) {
            var run = snapshot.run();
            totalRealised = totalRealised.add(run.realisedPnl());
            totalUnrealised = totalUnrealised.add(run.unrealisedPnl());
            runSnapshots.add(toRunSnapshot(snapshot));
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
                null,
                runSnapshots,
                indices,
                Instant.now()
        );
    }

    private RunSnapshotDto toRunSnapshot(RunCache.RunSnapshot snapshot) {
        var run = snapshot.run();
        List<LegSnapshotDto> legs = snapshot.legs().stream()
                .map(this::toLegSnapshot)
                .toList();

        return new RunSnapshotDto(
                run.id().toString(),
                run.status(),
                run.realisedPnl().amount().doubleValue(),
                run.unrealisedPnl().amount().doubleValue(),
                run.totalPnl().amount().doubleValue(),
                legs,
                run.updatedAt()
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
