package com.platform.ocr.controller;

import com.platform.ocr.model.agent.AgentPlan;
import com.platform.ocr.model.agent.AgentTask;
import com.platform.ocr.service.agent.AgentRegistry;
import com.platform.ocr.service.agent.HeartbeatMonitorService;
import com.platform.ocr.service.agent.MasterAgentService;
import com.platform.ocr.store.TaskStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.*;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/agent")
public class MasterAgentController {

    private static final Logger log = LoggerFactory.getLogger(MasterAgentController.class);

    private final MasterAgentService masterAgentService;
    private final AgentRegistry agentRegistry;
    private final TaskStore taskStore;
    private final HeartbeatMonitorService heartbeatMonitorService;

    public MasterAgentController(MasterAgentService masterAgentService,
                                  AgentRegistry agentRegistry,
                                  TaskStore taskStore,
                                  HeartbeatMonitorService heartbeatMonitorService) {
        this.masterAgentService = masterAgentService;
        this.agentRegistry = agentRegistry;
        this.taskStore = taskStore;
        this.heartbeatMonitorService = heartbeatMonitorService;
    }

    /**
     * 提交规划请求 — 接收自然语言意图，LLM 生成执行计划并异步执行。
     */
    @PostMapping("/plan")
    public ResponseEntity<Map<String, Object>> submitPlan(@RequestBody Map<String, Object> body) {
        String intent = (String) body.getOrDefault("intent", "");
        String sessionId = (String) body.getOrDefault("session_id",
                "plan-" + UUID.randomUUID().toString().substring(0, 8));
        Map<String, Object> context = (Map<String, Object>) body.getOrDefault("context", new LinkedHashMap<>());

        if (intent.isEmpty()) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("error", "intent is required");
            return ResponseEntity.badRequest().body(error);
        }

        AgentPlan plan = masterAgentService.createPlan(sessionId, intent, context);

        // 异步执行
        CompletableFuture.runAsync(() -> {
            try {
                masterAgentService.executePlan(plan);
            } catch (Exception e) {
                log.error("计划执行异常: planId={}", plan.getPlanId(), e);
            }
        });

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("plan_id", plan.getPlanId());
        response.put("session_id", sessionId);
        response.put("status", plan.getStatus());
        response.put("task_count", plan.getTasks().size());
        response.put("tasks", plan.getTasks());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/plans")
    public ResponseEntity<List<AgentPlan>> listPlans() {
        return ResponseEntity.ok(taskStore.getAllPlans());
    }

    @GetMapping("/plans/{planId}")
    public ResponseEntity<?> getPlan(@PathVariable String planId) {
        AgentPlan plan = taskStore.getPlan(planId);
        if (plan == null) {
            return ResponseEntity.status(404).body(Collections.singletonMap("error", "Plan not found"));
        }
        return ResponseEntity.ok(plan);
    }

    @GetMapping("/plans/{planId}/tasks")
    public ResponseEntity<List<AgentTask>> getPlanTasks(@PathVariable String planId) {
        return ResponseEntity.ok(taskStore.getTasksByPlan(planId));
    }

    @GetMapping("/capabilities")
    public ResponseEntity<?> getCapabilities() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("agents", agentRegistry.getAllAgents());
        return ResponseEntity.ok(result);
    }

    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter agentEvents() {
        return taskStore.createEmitter();
    }

    @GetMapping("/heartbeat/status")
    public ResponseEntity<Map<String, Object>> heartbeatStatus() {
        return ResponseEntity.ok(heartbeatMonitorService.getHeartbeatStatus());
    }
}
