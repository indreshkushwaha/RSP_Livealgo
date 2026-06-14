package com.recurrentsolution.trading.application.service;

import com.recurrentsolution.trading.application.port.*;
import com.recurrentsolution.trading.domain.leg.Leg;
import com.recurrentsolution.trading.domain.order.BrokerOrder;
import com.recurrentsolution.trading.domain.pair.OptionPair;
import com.recurrentsolution.trading.domain.run.Run;
import com.recurrentsolution.trading.domain.run.RunState;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Transactional persistence for run aggregates — invoked by {@code RunOrchestrator}
 * so Spring AOP intercepts every call (no self-invocation on the orchestrator).
 */
@Service
public class RunPersistenceService {

    private final RunRepository runRepository;
    private final RunStateRepository runStateRepository;
    private final LegRepository legRepository;
    private final OptionPairRepository optionPairRepository;
    private final BrokerOrderRepository orderRepository;

    public RunPersistenceService(
            RunRepository runRepository,
            RunStateRepository runStateRepository,
            LegRepository legRepository,
            OptionPairRepository optionPairRepository,
            BrokerOrderRepository orderRepository) {
        this.runRepository = runRepository;
        this.runStateRepository = runStateRepository;
        this.legRepository = legRepository;
        this.optionPairRepository = optionPairRepository;
        this.orderRepository = orderRepository;
    }

    @Transactional
    public void persistRunAndLegsAndOrders(Run run, List<Leg> legs, List<BrokerOrder> orders) {
        syncRunVersionFromDb(run);
        acknowledgePersistedRun(runRepository.save(run), run);
        persistPendingStates(run);
        legRepository.saveAll(legs);
        for (BrokerOrder o : orders) {
            saveOrder(o);
        }
    }

    @Transactional
    public void persistRunAndLegsPairsAndOrders(
            Run run, List<OptionPair> pairs, List<Leg> legs, List<BrokerOrder> orders) {
        syncRunVersionFromDb(run);
        acknowledgePersistedRun(runRepository.save(run), run);
        persistPendingStates(run);
        optionPairRepository.saveAll(pairs);
        legRepository.saveAll(legs);
        for (BrokerOrder o : orders) {
            saveOrder(o);
        }
    }

    @Transactional
    public void persistRunStateTransitions(Run run) {
        syncRunVersionFromDb(run);
        acknowledgePersistedRun(runRepository.save(run), run);
        persistPendingStates(run);
    }

    @Transactional
    public void persistRunOnly(Run run) {
        syncRunVersionFromDb(run);
        acknowledgePersistedRun(runRepository.save(run), run);
    }

    @Transactional
    public void persistLeg(Leg leg) {
        legRepository.save(leg);
    }

    @Transactional
    public void persistOrder(BrokerOrder order) {
        saveOrder(order);
    }

    @Transactional
    public void persistLegAndOrder(Leg leg, BrokerOrder order) {
        legRepository.save(leg);
        saveOrder(order);
    }

    @Transactional
    public void persistPair(OptionPair pair) {
        optionPairRepository.save(pair);
    }

    @Transactional
    public void persistRollOpening(Run run, OptionPair pair, List<Leg> newLegs, List<BrokerOrder> orders) {
        syncRunVersionFromDb(run);
        acknowledgePersistedRun(runRepository.save(run), run);
        persistPendingStates(run);
        optionPairRepository.save(pair);
        legRepository.saveAll(newLegs);
        for (BrokerOrder o : orders) {
            saveOrder(o);
        }
    }

    private void saveOrder(BrokerOrder order) {
        try {
            BrokerOrder saved = orderRepository.save(order);
            order.acknowledgePersistedVersion(saved.version());
        } catch (OptimisticLockingFailureException e) {
            orderRepository.findById(order.id()).ifPresent(fresh -> {
                order.acknowledgePersistedVersion(fresh.version());
            });
            throw e;
        }
    }

    private void persistPendingStates(Run run) {
        List<RunState> states = run.drainPendingStateTransitions();
        if (!states.isEmpty()) {
            runStateRepository.saveAll(states);
        }
    }

    private void syncRunVersionFromDb(Run run) {
        runRepository.findById(run.id())
                .ifPresent(fresh -> run.acknowledgePersistedVersion(fresh.version()));
    }

    private static void acknowledgePersistedRun(Run saved, Run target) {
        target.acknowledgePersistedVersion(saved.version());
    }
}
