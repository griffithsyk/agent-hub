package com.platform.agenthub.service.agent;

import com.platform.agenthub.model.agent.AgentRegistration;
import com.platform.agenthub.store.RemoteAgentStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;

@Service
public class HeartbeatMonitorService {

    private static final Logger log = LoggerFactory.getLogger(HeartbeatMonitorService.class);

    private final AgentRegistry agentRegistry;
    private final RemoteAgentStore remoteAgentStore;
    private final RestTemplate probeRestTemplate;

    @Value("${agent.heartbeat.probe-timeout-ms:5000}")
    private int probeTimeoutMs;

    @Value("${agent.heartbeat.offline-threshold:3}")
    private int offlineThreshold;

    public HeartbeatMonitorService(AgentRegistry agentRegistry,
                                   RemoteAgentStore remoteAgentStore) {
        this.agentRegistry = agentRegistry;
        this.remoteAgentStore = remoteAgentStore;
        this.probeRestTemplate = createProbeRestTemplate();
    }

    private RestTemplate createProbeRestTemplate() {
        RestTemplate rt = new RestTemplate();
        return rt;
    }

    public void processSelfHeartbeat(String agentId) {
        AgentRegistration agent = agentRegistry.findRegistration(agentId);
        if (agent == null) return;
        agent.setStatus("ONLINE");
        agent.setLastHeartbeatAt(java.time.Instant.now().toString());
        agent.setConsecutiveFailures(0);
        log.debug("Heartbeat received: agentId={}", agentId);
    }

    public void probeAllRemoteAgents() {
        List<AgentRegistration> remoteAgents = agentRegistry.findRemoteAgentsWithCallback();
        for (AgentRegistration agent : remoteAgents) {
            probeAgent(agent);
        }
    }

    private void probeAgent(AgentRegistration agent) {
        String url = agent.getCallbackUrl();
        try {
            ResponseEntity<String> response = probeRestTemplate.getForEntity(url, String.class);
            if (response.getStatusCode().is2xxSuccessful()) {
                agent.setStatus("ONLINE");
                agent.setLastProbeAt(java.time.Instant.now().toString());
                agent.setConsecutiveFailures(0);
            } else {
                handleProbeFailure(agent);
            }
        } catch (Exception e) {
            handleProbeFailure(agent);
        }
    }

    private void handleProbeFailure(AgentRegistration agent) {
        int failures = agent.getConsecutiveFailures() + 1;
        agent.setConsecutiveFailures(failures);
        agent.setLastProbeAt(java.time.Instant.now().toString());
        if (failures >= offlineThreshold) {
            agent.setStatus("OFFLINE");
            log.warn("Agent OFFLINE: id={}, consecutiveFailures={}", agent.getAgentId(), failures);
        }
    }

    public Map<String, Object> getHeartbeatStatus() {
        List<AgentRegistration> allAgents = agentRegistry.getAllAgents();
        List<Map<String, Object>> agentList = new ArrayList<>();
        int online = 0, offline = 0, unknown = 0;

        for (AgentRegistration agent : allAgents) {
            String status = agent.getStatus();
            if ("BUILTIN".equals(agent.getAgentType())) {
                status = "ONLINE";
            }
            if (status == null) status = "UNKNOWN";

            switch (status) {
                case "ONLINE": online++; break;
                case "OFFLINE": offline++; break;
                default: unknown++; break;
            }

            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("agent_id", agent.getAgentId());
            entry.put("name", agent.getName());
            entry.put("agent_type", agent.getAgentType());
            entry.put("capability", agent.getCapability());
            entry.put("merchant_name", agent.getMerchantName());
            entry.put("status", status);
            entry.put("last_heartbeat_at", agent.getLastHeartbeatAt());
            entry.put("last_probe_at", agent.getLastProbeAt());
            agentList.add(entry);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("total", allAgents.size());
        summary.put("online", online);
        summary.put("offline", offline);
        summary.put("unknown", unknown);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("agents", agentList);
        result.put("summary", summary);
        return result;
    }
}
