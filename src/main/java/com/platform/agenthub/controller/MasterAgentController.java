package com.platform.agenthub.controller;

import com.platform.agenthub.model.agent.AgentPlan;
import com.platform.agenthub.model.agent.AgentTask;
import com.platform.agenthub.service.agent.AgentRegistry;
import com.platform.agenthub.service.agent.HeartbeatMonitorService;
import com.platform.agenthub.service.agent.MasterAgentService;
import com.platform.agenthub.store.TaskStore;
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
     * 提交规划请求 — 创建空计划（PLANNING），异步执行 LLM 规划，完成后等待用户确认。
     */
    @PostMapping("/plan")
    public ResponseEntity<Map<String, Object>> submitPlan(@RequestBody Map<String, Object> body) {
        String intent = (String) body.getOrDefault("intent", "");
        String sessionId = (String) body.getOrDefault("session_id",
                "plan-" + UUID.randomUUID().toString().substring(0, 8));
        Map<String, Object> context = (Map<String, Object>) body.getOrDefault("context", new LinkedHashMap<>());
        String modelConfigId = (String) body.getOrDefault("model_config_id", "");
        String userAccountId = (String) body.getOrDefault("user_account_id", "");
        String promptConfigId = (String) body.getOrDefault("prompt_config_id", "");

        if (intent.isEmpty()) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("error", "intent is required");
            return ResponseEntity.badRequest().body(error);
        }

        AgentPlan plan = masterAgentService.createPlan(sessionId, intent, context, modelConfigId, userAccountId);
        plan.setPromptConfigId(promptConfigId.isEmpty() ? null : promptConfigId);
        Map<String, Object> contextRef = context;

        CompletableFuture.runAsync(() -> {
            try {
                masterAgentService.planAsync(plan, contextRef);
            } catch (Exception e) {
                log.error("计划规划异常: planId={}", plan.getPlanId(), e);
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

    /**
     * 确认计划 — 从 PENDING_CONFIRMATION 进入 COLLECTING 材料收集阶段。
     */
    @PostMapping("/plans/{planId}/confirm")
    public ResponseEntity<Map<String, Object>> confirmPlan(@PathVariable String planId) {
        AgentPlan plan = taskStore.getPlan(planId);
        if (plan == null) {
            return ResponseEntity.status(404).body(Collections.singletonMap("error", "Plan not found"));
        }
        if (!"PENDING_CONFIRMATION".equals(plan.getStatus())) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("error", "Plan is not awaiting confirmation, current status: " + plan.getStatus());
            return ResponseEntity.badRequest().body(error);
        }

        masterAgentService.enterCollectingPhase(plan);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("plan_id", planId);
        response.put("status", "COLLECTING");
        response.put("collected_context", plan.getCollectedContext());
        return ResponseEntity.ok(response);
    }

    /**
     * 提交材料并执行 — 从 COLLECTING 进入 EXECUTING。
     */
    @PostMapping("/plans/{planId}/execute")
    public ResponseEntity<Map<String, Object>> executePlan(
            @PathVariable String planId,
            @RequestBody(required = false) Map<String, Object> body) {
        AgentPlan plan = taskStore.getPlan(planId);
        if (plan == null) {
            return ResponseEntity.status(404).body(Collections.singletonMap("error", "Plan not found"));
        }
        if (!"COLLECTING".equals(plan.getStatus())) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("error", "Plan is not in collecting phase, current status: " + plan.getStatus());
            return ResponseEntity.badRequest().body(error);
        }

        Map<String, Object> userContext = (body != null)
                ? (Map<String, Object>) body.getOrDefault("context", new LinkedHashMap<>())
                : new LinkedHashMap<>();

        masterAgentService.startExecution(plan, userContext);

        CompletableFuture.runAsync(() -> {
            try {
                masterAgentService.executePlan(plan);
            } catch (Exception e) {
                log.error("计划执行异常: planId={}", planId, e);
            }
        });

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("plan_id", planId);
        response.put("status", "EXECUTING");
        response.put("message", "Execution started");
        return ResponseEntity.ok(response);
    }

    /**
     * 执行中补充信息 — 子智能体需要更多信息时，用户通过此端点提交。
     */
    @PostMapping("/plans/{planId}/provide-info")
    public ResponseEntity<Map<String, Object>> provideInfo(
            @PathVariable String planId,
            @RequestBody Map<String, Object> body) {
        AgentPlan plan = taskStore.getPlan(planId);
        if (plan == null) {
            return ResponseEntity.status(404).body(Collections.singletonMap("error", "Plan not found"));
        }
        if (!"AWAITING_USER_INPUT".equals(plan.getStatus())) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("error", "Plan is not awaiting input, current status: " + plan.getStatus());
            return ResponseEntity.badRequest().body(error);
        }

        boolean resolved = masterAgentService.provideUserInfo(planId, body);
        if (!resolved) {
            return ResponseEntity.status(409)
                    .body(Collections.singletonMap("error", "No pending execution waiting for this plan"));
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("plan_id", planId);
        response.put("status", "EXECUTING");
        response.put("message", "信息已提交，执行继续");
        return ResponseEntity.ok(response);
    }

    /**
     * 取消计划 — 用户拒绝执行。
     */
    @PostMapping("/plans/{planId}/reject")
    public ResponseEntity<Map<String, Object>> rejectPlan(@PathVariable String planId) {
        AgentPlan plan = taskStore.getPlan(planId);
        if (plan == null) {
            return ResponseEntity.status(404).body(Collections.singletonMap("error", "Plan not found"));
        }

        plan.setStatus("CANCELLED");
        plan.setCompletedAt(java.time.Instant.now().toString());
        taskStore.savePlan(plan);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("plan_id", planId);
        response.put("status", "CANCELLED");
        return ResponseEntity.ok(response);
    }

    /**
     * 对话式交互 — 用户发送消息，LLM 继续对话或输出最终计划。
     */
    @PostMapping("/plans/{planId}/chat")
    public ResponseEntity<Map<String, Object>> chat(@PathVariable String planId, @RequestBody Map<String, Object> body) {
        AgentPlan plan = taskStore.getPlan(planId);
        if (plan == null) {
            return ResponseEntity.status(404).body(Collections.singletonMap("error", "Plan not found"));
        }
        if (!"CONVERSING".equals(plan.getStatus())) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("error", "Plan is not in conversation mode, current status: " + plan.getStatus());
            return ResponseEntity.badRequest().body(error);
        }
        if (plan.isLlmProcessing()) {
            return ResponseEntity.status(409)
                    .body(Collections.singletonMap("error", "LLM 正在处理中，请稍后再试"));
        }

        String userMessage = (String) body.getOrDefault("message", "");
        List<Map<String, Object>> attachments = (List<Map<String, Object>>) body.getOrDefault("attachments", new ArrayList<>());
        if (userMessage.isEmpty() && attachments.isEmpty()) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("error", "message or attachments required");
            return ResponseEntity.badRequest().body(error);
        }

        Map<String, Object> context = (Map<String, Object>) body.getOrDefault("context", new LinkedHashMap<>());

        int msgIndex = plan.getMessages().size();
        for (Map<String, Object> att : attachments) {
            att.put("message_index", msgIndex);
            plan.addUploadedFile(att);
        }
        taskStore.savePlan(plan);

        masterAgentService.chat(plan, userMessage, context);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("plan_id", planId);
        response.put("status", plan.getStatus());
        response.put("messages", plan.getMessages());
        response.put("uploaded_files", plan.getUploadedFiles());
        if (plan.getTasks() != null && !plan.getTasks().isEmpty()) {
            response.put("tasks", plan.getTasks());
            response.put("intent_analysis", plan.getIntentAnalysis());
            response.put("agent_selection_reasoning", plan.getAgentSelectionReasoning());
        }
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
