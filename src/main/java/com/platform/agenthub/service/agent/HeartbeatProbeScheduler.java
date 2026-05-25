package com.platform.agenthub.service.agent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class HeartbeatProbeScheduler {

    private static final Logger log = LoggerFactory.getLogger(HeartbeatProbeScheduler.class);

    private final HeartbeatMonitorService heartbeatMonitorService;

    public HeartbeatProbeScheduler(HeartbeatMonitorService heartbeatMonitorService) {
        this.heartbeatMonitorService = heartbeatMonitorService;
    }

    @Scheduled(fixedDelayString = "${agent.heartbeat.probe-interval-ms:30000}")
    public void probeAgents() {
        try {
            heartbeatMonitorService.probeAllRemoteAgents();
        } catch (Exception e) {
            log.error("Heartbeat probe failed", e);
        }
    }
}
