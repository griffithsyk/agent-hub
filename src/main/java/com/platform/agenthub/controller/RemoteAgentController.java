package com.platform.agenthub.controller;

import com.platform.agenthub.model.agent.AgentRegistration;
import com.platform.agenthub.model.agent.CapabilityDefinition;
import com.platform.agenthub.service.agent.AgentRegistry;
import com.platform.agenthub.store.CapabilityDefinitionStore;
import com.platform.agenthub.store.RemoteAgentStore;
import com.platform.agenthub.service.agent.HeartbeatMonitorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/agent/register")
public class RemoteAgentController {

    private static final Logger log = LoggerFactory.getLogger(RemoteAgentController.class);

    private final RemoteAgentStore remoteAgentStore;
    private final AgentRegistry agentRegistry;
    private final CapabilityDefinitionStore capabilityStore;
    private final HeartbeatMonitorService heartbeatMonitorService;

    public RemoteAgentController(RemoteAgentStore remoteAgentStore, AgentRegistry agentRegistry,
                                 CapabilityDefinitionStore capabilityStore,
                                 HeartbeatMonitorService heartbeatMonitorService) {
        this.remoteAgentStore = remoteAgentStore;
        this.agentRegistry = agentRegistry;
        this.capabilityStore = capabilityStore;
        this.heartbeatMonitorService = heartbeatMonitorService;
    }

    @GetMapping
    public ResponseEntity<List<AgentRegistration>> listRemoteAgents() {
        return ResponseEntity.ok(remoteAgentStore.getAll());
    }

    @PostMapping
    public ResponseEntity<?> registerRemoteAgent(@RequestBody Map<String, Object> body) {
        String name = (String) body.getOrDefault("name", "");
        String capability = (String) body.getOrDefault("capability", "");
        String callbackUrl = (String) body.getOrDefault("callback_url", "");
        String merchantName = (String) body.getOrDefault("merchant_name", "");

        if (capability.isEmpty()) {
            return badRequest("capability is required");
        }
        CapabilityDefinition capDef = capabilityStore.findByCode(capability);
        if (capDef == null) {
            return badRequest("能力标识不在已发布的能力目录中: " + capability);
        }
        if (!capDef.isPublished()) {
            return badRequest("该能力尚未发布，无法注册: " + capability);
        }
        if (callbackUrl.isEmpty() || (!callbackUrl.startsWith("http://") && !callbackUrl.startsWith("https://"))) {
            return badRequest("callback_url must be a valid HTTP(S) URL");
        }

        String agentId = "remote-" + UUID.randomUUID().toString().substring(0, 8);
        if (agentRegistry.findRegistration(agentId) != null) {
            return badRequest("Agent ID conflict, please retry");
        }

        AgentRegistration reg = new AgentRegistration();
        reg.setAgentId(agentId);
        reg.setName(name.isEmpty() ? capability : name);
        reg.setCapability(capability);
        reg.setDescription((String) body.getOrDefault("description", ""));
        reg.setPriority(clampPriority(body.get("priority")));
        reg.setVersion("1.0.0");
        reg.setActive(true);
        reg.setCallbackUrl(callbackUrl);
        reg.setOutputKey((String) body.getOrDefault("output_key", capability));
        reg.setAgentType("REMOTE");
        reg.setRegisteredAt(Instant.now().toString());
        reg.setReviewStatus("PENDING");
        reg.setMerchantName(merchantName);

        @SuppressWarnings("unchecked")
        List<String> reqCaps = (List<String>) body.getOrDefault("required_capabilities", Collections.emptyList());
        reg.setRequiredCapabilities(reqCaps);

        @SuppressWarnings("unchecked")
        List<String> ctxKeys = (List<String>) body.getOrDefault("context_keys", Collections.emptyList());
        reg.setContextKeys(ctxKeys);

        remoteAgentStore.add(reg);

        log.info("Remote agent registered via API: id={}, capability={}, callback={}", agentId, capability, callbackUrl);
        return ResponseEntity.status(HttpStatus.CREATED).body(reg);
    }

    @DeleteMapping("/{agentId}")
    public ResponseEntity<?> unregisterRemoteAgent(@PathVariable String agentId) {
        AgentRegistration existing = agentRegistry.findRegistration(agentId);
        if (existing == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Collections.singletonMap("error", "Agent not found: " + agentId));
        }
        if (!"REMOTE".equals(existing.getAgentType())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Collections.singletonMap("error", "Cannot unregister built-in agent: " + agentId));
        }

        AgentRegistration removed = remoteAgentStore.remove(agentId);
        if (removed != null) {
            agentRegistry.deregister(agentId);
            log.info("Remote agent unregistered: id={}", agentId);
        }
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{agentId}")
    public ResponseEntity<?> updateRemoteAgent(@PathVariable String agentId, @RequestBody Map<String, Object> body) {
        AgentRegistration existing = agentRegistry.findRegistration(agentId);
        if (existing == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Collections.singletonMap("error", "Agent not found: " + agentId));
        }

        if (body.containsKey("priority")) existing.setPriority(clampPriority(body.get("priority")));
        if (body.containsKey("name")) existing.setName((String) body.get("name"));
        if (body.containsKey("description")) existing.setDescription((String) body.get("description"));
        if (body.containsKey("callback_url")) existing.setCallbackUrl((String) body.get("callback_url"));
        if (body.containsKey("output_key")) existing.setOutputKey((String) body.get("output_key"));
        if (body.containsKey("merchant_name")) existing.setMerchantName((String) body.get("merchant_name"));

        remoteAgentStore.persistSync();
        log.info("Remote agent updated: id={}, fields={}", agentId, body.keySet());
        return ResponseEntity.ok(existing);
    }

    @GetMapping("/pending")
    public ResponseEntity<List<AgentRegistration>> listPending() {
        return ResponseEntity.ok(agentRegistry.findPending());
    }

    @PatchMapping("/{agentId}/approve")
    public ResponseEntity<?> approve(@PathVariable String agentId, @RequestBody(required = false) Map<String, Object> body) {
        String comment = body != null ? (String) body.getOrDefault("comment", "") : "";
        AgentRegistration approved = agentRegistry.approve(agentId, comment);
        if (approved == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Collections.singletonMap("error", "Agent not found: " + agentId));
        }
        remoteAgentStore.persistSync();
        return ResponseEntity.ok(approved);
    }

    @PatchMapping("/{agentId}/reject")
    public ResponseEntity<?> reject(@PathVariable String agentId, @RequestBody(required = false) Map<String, Object> body) {
        String comment = body != null ? (String) body.getOrDefault("comment", "") : "";
        AgentRegistration rejected = agentRegistry.reject(agentId, comment);
        if (rejected == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Collections.singletonMap("error", "Agent not found: " + agentId));
        }
        remoteAgentStore.persistSync();
        return ResponseEntity.ok(rejected);
    }

    @PostMapping("/{agentId}/heartbeat")
    public ResponseEntity<?> heartbeat(@PathVariable String agentId) {
        AgentRegistration agent = agentRegistry.findRegistration(agentId);
        if (agent == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Collections.singletonMap("error", "Agent not found: " + agentId));
        }
        heartbeatMonitorService.processSelfHeartbeat(agentId);
        AgentRegistration updated = agentRegistry.findRegistration(agentId);
        return ResponseEntity.ok(updated);
    }

    private int clampPriority(Object value) {
        if (value instanceof Number) {
            return Math.max(1, Math.min(10, ((Number) value).intValue()));
        }
        return 5;
    }

    private ResponseEntity<Map<String, String>> badRequest(String message) {
        Map<String, String> error = new LinkedHashMap<>();
        error.put("error", message);
        return ResponseEntity.badRequest().body(error);
    }
}
