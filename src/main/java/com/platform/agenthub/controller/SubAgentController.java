package com.platform.agenthub.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.dto.AclEnvelope;
import com.platform.agenthub.model.dto.CloudEvent;
import com.platform.agenthub.service.DaprPublisherService;
import com.platform.agenthub.service.agent.SubAgent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 子智能体 Dapr 入口 — 接收 agent.task.dispatch 消息，
 * 路由到对应 SubAgent 执行，发布结果到 agent.task.result。
 */
@RestController
public class SubAgentController {

    private static final Logger log = LoggerFactory.getLogger(SubAgentController.class);

    private final List<SubAgent> subAgents;
    private final DaprPublisherService daprPublisherService;
    private final ObjectMapper objectMapper;

    public SubAgentController(List<SubAgent> subAgents,
                              DaprPublisherService daprPublisherService,
                              ObjectMapper objectMapper) {
        this.subAgents = subAgents;
        this.daprPublisherService = daprPublisherService;
        this.objectMapper = objectMapper;
    }

    /**
     * 接收 Dapr 派发的任务 — CloudEvent 格式或直接 JSON。
     */
    @PostMapping("/dapr/agent/dispatch")
    public void handleTaskDispatch(@RequestBody byte[] body) {
        AclEnvelope envelope = unwrapEnvelope(body);
        if (envelope == null) {
            return;
        }

        Map<String, Object> payload = envelope.getPayload();
        String taskId = (String) payload.get("task_id");
        String planId = (String) payload.get("plan_id");
        String capability = (String) payload.get("capability");
        String assignedAgentId = (String) payload.get("assigned_agent_id");

        @SuppressWarnings("unchecked")
        Map<String, Object> input = (Map<String, Object>) payload.getOrDefault("input", new LinkedHashMap<>());

        log.info("收到任务派发: taskId={}, capability={}, assignedAgent={}", taskId, capability, assignedAgentId);

        SubAgent agent = findAgent(assignedAgentId, capability);
        if (agent == null) {
            publishError(taskId, planId, envelope.getSessionId(), assignedAgentId,
                    "无可用的子智能体: " + capability);
            return;
        }

        long start = System.currentTimeMillis();
        try {
            Map<String, Object> result = agent.execute(input);
            long elapsed = System.currentTimeMillis() - start;
            boolean success = !result.containsKey("error");
            publishResult(taskId, planId, envelope.getSessionId(),
                    agent.getAgentId(), result, success ? "SUCCESS" : "FAILED", elapsed);
            log.info("子智能体执行完成: taskId={}, agent={}, elapsed={}ms", taskId, agent.getAgentId(), elapsed);
        } catch (Exception e) {
            long elapsed = System.currentTimeMillis() - start;
            Map<String, Object> errorResult = new LinkedHashMap<>();
            errorResult.put("error", e.getMessage());
            publishResult(taskId, planId, envelope.getSessionId(),
                    agent.getAgentId(), errorResult, "FAILED", elapsed);
            log.error("子智能体执行失败: taskId={}, agent={}", taskId, agent.getAgentId(), e);
        }
    }

    private SubAgent findAgent(String agentId, String capability) {
        if (agentId != null) {
            for (SubAgent agent : subAgents) {
                if (agentId.equals(agent.getAgentId())) {
                    return agent;
                }
            }
        }
        for (SubAgent agent : subAgents) {
            if (capability.equals(agent.getCapability())) {
                return agent;
            }
        }
        return null;
    }

    private void publishResult(String taskId, String planId, String sessionId,
                               String agentId, Map<String, Object> output,
                               String status, long elapsedMs) {
        try {
            Map<String, Object> resultPayload = new LinkedHashMap<>();
            resultPayload.put("task_id", taskId);
            resultPayload.put("plan_id", planId);
            resultPayload.put("agent_id", agentId);
            resultPayload.put("status", status);
            resultPayload.put("output", output);
            resultPayload.put("elapsed_ms", elapsedMs);

            AclEnvelope resultEnvelope = new AclEnvelope(
                    UUID.randomUUID().toString(),
                    "agent.task.result",
                    sessionId,
                    "INFORM",
                    "agent.task.result",
                    resultPayload
            );
            daprPublisherService.publishTaskResult(resultEnvelope);
        } catch (Exception e) {
            log.error("发布任务结果失败: taskId={}", taskId, e);
        }
    }

    private void publishError(String taskId, String planId, String sessionId,
                              String agentId, String errorMsg) {
        Map<String, Object> errorResult = new LinkedHashMap<>();
        errorResult.put("error", errorMsg);
        publishResult(taskId, planId, sessionId, agentId, errorResult, "FAILED", 0);
    }

    private AclEnvelope unwrapEnvelope(byte[] body) {
        try {
            CloudEvent cloudEvent = objectMapper.readValue(body, CloudEvent.class);
            if (cloudEvent.getData() != null) {
                log.info("收到 CloudEvent: cloudEventId={}, topic={}", cloudEvent.getId(), cloudEvent.getTopic());
                return objectMapper.convertValue(cloudEvent.getData(), AclEnvelope.class);
            }
            return objectMapper.readValue(body, AclEnvelope.class);
        } catch (Exception e) {
            log.error("反序列化任务派发消息失败", e);
            return null;
        }
    }
}
