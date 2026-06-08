package com.recurrentsolution.trading.runtime.snapshot;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Pushes dashboard snapshots to STOMP subscribers every {@code snapshot-interval-ms}.
 */
@Component
public class DashboardSnapshotBroadcaster {

    private static final Logger log = LoggerFactory.getLogger(DashboardSnapshotBroadcaster.class);

    public static final String TOPIC_DASHBOARD = "/topic/dashboard";

    private final DashboardSnapshotBuilder snapshotBuilder;
    private final SimpMessagingTemplate messagingTemplate;

    public DashboardSnapshotBroadcaster(
            DashboardSnapshotBuilder snapshotBuilder,
            SimpMessagingTemplate messagingTemplate) {
        this.snapshotBuilder = snapshotBuilder;
        this.messagingTemplate = messagingTemplate;
    }

    @Scheduled(fixedDelayString = "${app.trading.websocket.snapshot-interval-ms}")
    public void broadcast() {
        try {
            DashboardSnapshotDto snapshot = snapshotBuilder.build();
            messagingTemplate.convertAndSend(TOPIC_DASHBOARD, snapshot);
        } catch (Exception e) {
            log.warn("DashboardSnapshotBroadcaster: failed to broadcast snapshot — {}", e.getMessage());
        }
    }
}
