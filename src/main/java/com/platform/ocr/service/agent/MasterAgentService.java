package com.platform.ocr.service.agent;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.ocr.model.agent.AgentBid;
import com.platform.ocr.model.agent.AgentPlan;
import com.platform.ocr.model.agent.AgentRegistration;
import com.platform.ocr.model.agent.AgentTask;
import com.platform.ocr.store.TaskStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/**
 * 主智能体服务 — LLM 驱动的任务规划与编排。
 * <p>
 * 核心流程：
 * 1. 接收用户意图，调用 LLM 生成执行计划
 * 2. 按拓扑序执行计划中的任务
 * 3. 规则匹配子智能体 → 优先级排序 → 竞标机制
 * 4. 汇聚结果，完成计划
 */
@Service
public class MasterAgentService {

    private static final Logger log = LoggerFactory.getLogger(MasterAgentService.class);

    private final RestTemplate restTemplate;
    private final RestTemplate remoteRestTemplate;
    private final ObjectMapper objectMapper;
    private final AgentRegistry agentRegistry;
    private final TaskStore taskStore;
    private final List<SubAgent> subAgents;
    private final SubAgentDispatcher subAgentDispatcher;

    @Value("${vlm.extractor.api-url:http://localhost:8000/v1/chat/completions}")
    private String llmApiUrl;

    @Value("${vlm.extractor.api-key:sk-placeholder}")
    private String llmApiKey;

    @Value("${vlm.extractor.model:qwen-vl-plus}")
    private String llmModel;

    @Value("${agent.planning.enabled:true}")
    private boolean llmPlanningEnabled;

    @Value("${agent.dapr.enabled:true}")
    private boolean daprDispatchEnabled;

    @Value("${agent.dapr.dispatch-timeout-seconds:60}")
    private int dispatchTimeoutSeconds;

    public MasterAgentService(RestTemplate restTemplate,
                              @Qualifier("remoteAgentRestTemplate") RestTemplate remoteRestTemplate,
                              ObjectMapper objectMapper,
                              AgentRegistry agentRegistry, TaskStore taskStore,
                              List<SubAgent> subAgents, SubAgentDispatcher subAgentDispatcher) {
        this.restTemplate = restTemplate;
        this.remoteRestTemplate = remoteRestTemplate;
        this.objectMapper = objectMapper;
        this.agentRegistry = agentRegistry;
        this.taskStore = taskStore;
        this.subAgents = subAgents;
        this.subAgentDispatcher = subAgentDispatcher;
    }

    /**
     * 创建执行计划 — LLM 分析用户意图并生成任务编排。
     */
    public AgentPlan createPlan(String sessionId, String userIntent, Map<String, Object> context) {
        log.info("主智能体收到规划请求: sessionId={}, intent={}", sessionId, userIntent);

        AgentPlan plan = new AgentPlan();
        plan.setPlanId(UUID.randomUUID().toString());
        plan.setSessionId(sessionId);
        plan.setUserIntent(userIntent);

        if (llmPlanningEnabled) {
            try {
                List<AgentTask> tasks = generateTasksWithLLM(userIntent, context, plan.getPlanId(), sessionId);
                plan.setTasks(tasks);
            } catch (Exception e) {
                log.warn("LLM 规划失败，使用默认管道: {}", e.getMessage());
                plan.setTasks(buildAutoPipeline(plan.getPlanId(), sessionId, context));
            }
        } else {
            plan.setTasks(buildAutoPipeline(plan.getPlanId(), sessionId, context));
        }

        taskStore.savePlan(plan);
        log.info("执行计划创建完成: planId={}, 任务数={}", plan.getPlanId(), plan.getTasks().size());
        return plan;
    }

    /**
     * 执行计划 — 按依赖拓扑排序，逐批推进。
     */
    public void executePlan(AgentPlan plan) {
        plan.setStatus("EXECUTING");
        taskStore.savePlan(plan);

        // 持续推进直到全部完成
        while (hasPendingTasks(plan)) {
            List<AgentTask> ready = findReadyTasks(plan);
            if (ready.isEmpty()) {
                // 检查是否有未完成的在跑任务
                boolean hasRunning = plan.getTasks().stream()
                        .anyMatch(t -> "DISPATCHED".equals(t.getStatus()) || "BIDDING".equals(t.getStatus()));
                if (!hasRunning) {
                    break; // 死锁或全部失败
                }
                try { Thread.sleep(100); } catch (InterruptedException ignored) { break; }
                continue;
            }

            for (AgentTask task : ready) {
                injectDependencies(plan, task);
                executeTask(plan, task);
            }
        }

        // 汇聚结果
        boolean allSuccess = plan.getTasks().stream()
                .allMatch(t -> "SUCCESS".equals(t.getStatus()));
        plan.setStatus(allSuccess ? "COMPLETED" : "FAILED");
        plan.setCompletedAt(java.time.Instant.now().toString());
        plan.setResult(aggregateResults(plan));
        taskStore.savePlan(plan);

        log.info("计划执行完成: planId={}, status={}, 任务数={}",
                plan.getPlanId(), plan.getStatus(), plan.getTasks().size());
    }

    /**
     * 执行单个任务：规则匹配 → 优先级 → 竞标 → Dapr 派发/进程内调用。
     */
    private void executeTask(AgentPlan plan, AgentTask task) {
        AgentRegistry.SelectionResult selection = agentRegistry.selectAgent(task);

        if (selection.needsBidding) {
            task.setStatus("BIDDING");
            taskStore.saveTask(task);
            taskStore.pushSse("task_bidding", task);

            List<AgentRegistration> candidates = agentRegistry.findByCapability(task.getCapability());
            for (AgentRegistration candidate : candidates) {
                SubAgent agent = findSubAgent(candidate.getAgentId());
                if (agent != null) {
                    AgentBid bid = agent.estimateBid(task.getTaskId(), task.getInput());
                    agentRegistry.submitBid(bid);
                }
            }

            AgentBid winner = agentRegistry.evaluateBids(task.getTaskId());
            if (winner != null) {
                task.setBidWinner(winner);
                task.setAssignedAgentId(winner.getAgentId());
                taskStore.pushSse("bid_result", winner);
            }
        } else if (selection.agent != null) {
            task.setAssignedAgentId(selection.agent.getAgentId());
        }

        // 根据配置选择执行方式
        AgentRegistration reg = task.getAssignedAgentId() != null
                ? agentRegistry.findRegistration(task.getAssignedAgentId()) : null;

        if (reg != null && reg.getCallbackUrl() != null && !reg.getCallbackUrl().isEmpty()) {
            executeViaHttp(task, reg.getCallbackUrl());
        } else if (daprDispatchEnabled) {
            executeViaDapr(task);
        } else {
            executeInProcess(task);
        }

        taskStore.saveTask(task);
        taskStore.pushSse("task_completed", task);
    }

    /**
     * Dapr 派发模式 — 通过消息总线异步执行子智能体。
     */
    private void executeViaDapr(AgentTask task) {
        task.setStatus("DISPATCHED");
        taskStore.saveTask(task);
        taskStore.pushSse("task_dispatched", task);

        if (task.getAssignedAgentId() != null) {
            agentRegistry.adjustLoad(task.getAssignedAgentId(), 1);
        }

        long start = System.currentTimeMillis();

        try {
            CompletableFuture<Map<String, Object>> future = subAgentDispatcher.dispatch(task);
            Map<String, Object> result = future.get(dispatchTimeoutSeconds, TimeUnit.SECONDS);
            long elapsed = System.currentTimeMillis() - start;

            @SuppressWarnings("unchecked")
            Map<String, Object> output = (Map<String, Object>) result.get("output");
            String resultStatus = (String) result.get("status");
            String agentId = (String) result.get("agent_id");

            if (output != null) {
                task.setOutput(output);
                task.setStatus("FAILED".equals(resultStatus) ? "FAILED" :
                        (output.containsKey("error") ? "FAILED" : "SUCCESS"));
            } else {
                task.setOutput(result);
                task.setStatus("FAILED".equals(resultStatus) ? "FAILED" :
                        (result.containsKey("error") ? "FAILED" : "SUCCESS"));
            }
            task.setCompletedAt(java.time.Instant.now().toString());

            if (agentId != null) {
                agentRegistry.updateMetrics(agentId, elapsed, "SUCCESS".equals(task.getStatus()));
                agentRegistry.adjustLoad(agentId, -1);
            }

            log.info("Dapr 任务完成: taskId={}, agent={}, status={}, elapsed={}ms",
                    task.getTaskId(), agentId, task.getStatus(), elapsed);
        } catch (TimeoutException e) {
            task.setStatus("FAILED");
            task.setErrorMsg("任务执行超时 (" + dispatchTimeoutSeconds + "s)");
            task.setCompletedAt(java.time.Instant.now().toString());
            if (task.getAssignedAgentId() != null) {
                agentRegistry.adjustLoad(task.getAssignedAgentId(), -1);
            }
            log.error("Dapr 任务超时: taskId={}", task.getTaskId());
        } catch (Exception e) {
            task.setStatus("FAILED");
            task.setErrorMsg(e.getMessage());
            task.setCompletedAt(java.time.Instant.now().toString());
            if (task.getAssignedAgentId() != null) {
                agentRegistry.adjustLoad(task.getAssignedAgentId(), -1);
            }
            log.error("Dapr 任务执行失败: taskId={}", task.getTaskId(), e);
        }
    }

    /**
     * 进程内直接调用模式 — fallback 或 Dapr 未启用时使用。
     */
    private void executeInProcess(AgentTask task) {
        task.setStatus("RUNNING");
        taskStore.saveTask(task);
        taskStore.pushSse("task_started", task);

        long start = System.currentTimeMillis();
        SubAgent executor = findSubAgent(task.getAssignedAgentId());
        if (executor == null) {
            executor = subAgents.stream()
                    .filter(a -> a.getCapability().equals(task.getCapability()))
                    .findFirst().orElse(null);
        }

        if (executor != null) {
            try {
                agentRegistry.adjustLoad(executor.getAgentId(), 1);
                Map<String, Object> result = executor.execute(task.getInput());
                long elapsed = System.currentTimeMillis() - start;

                task.setOutput(result);
                task.setStatus(result.containsKey("error") ? "FAILED" : "SUCCESS");
                task.setCompletedAt(java.time.Instant.now().toString());
                agentRegistry.updateMetrics(executor.getAgentId(), elapsed, !result.containsKey("error"));
                agentRegistry.adjustLoad(executor.getAgentId(), -1);

                log.info("进程内任务完成: taskId={}, agent={}, status={}, elapsed={}ms",
                        task.getTaskId(), executor.getAgentId(), task.getStatus(), elapsed);
            } catch (Exception e) {
                task.setStatus("FAILED");
                task.setErrorMsg(e.getMessage());
                task.setCompletedAt(java.time.Instant.now().toString());
                agentRegistry.adjustLoad(executor.getAgentId(), -1);
                log.error("进程内任务执行失败: taskId={}", task.getTaskId(), e);
            }
        } else {
            task.setStatus("FAILED");
            task.setErrorMsg("无可用的子智能体: " + task.getCapability());
            task.setCompletedAt(java.time.Instant.now().toString());
        }
    }

    private void executeViaHttp(AgentTask task, String callbackUrl) {
        task.setStatus("RUNNING");
        taskStore.saveTask(task);
        taskStore.pushSse("task_started", task);

        if (task.getAssignedAgentId() != null) {
            agentRegistry.adjustLoad(task.getAssignedAgentId(), 1);
        }

        long start = System.currentTimeMillis();

        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("task_id", task.getTaskId());
            payload.put("plan_id", task.getPlanId());
            payload.put("session_id", task.getSessionId());
            payload.put("capability", task.getCapability());
            payload.put("input", task.getInput() != null ? task.getInput() : new LinkedHashMap<>());

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-Agent-Platform", "mvp-ocr-agent");

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);
            ResponseEntity<Map> response = remoteRestTemplate.exchange(
                    callbackUrl, HttpMethod.POST, entity, Map.class);

            long elapsed = System.currentTimeMillis() - start;
            Map<String, Object> body = response.getBody();

            if (body != null) {
                @SuppressWarnings("unchecked")
                Map<String, Object> output = body.containsKey("output")
                        ? (Map<String, Object>) body.get("output") : body;
                task.setOutput(output);
                boolean hasError = output.containsKey("error") || response.getStatusCode().isError();
                task.setStatus(hasError ? "FAILED" : "SUCCESS");
            } else {
                task.setStatus("FAILED");
                Map<String, Object> errorResult = new LinkedHashMap<>();
                errorResult.put("error", "Empty response from remote agent");
                task.setOutput(errorResult);
            }
            task.setCompletedAt(java.time.Instant.now().toString());
            if (task.getAssignedAgentId() != null) {
                agentRegistry.updateMetrics(task.getAssignedAgentId(), elapsed, "SUCCESS".equals(task.getStatus()));
                agentRegistry.adjustLoad(task.getAssignedAgentId(), -1);
            }

            log.info("Remote task completed: taskId={}, agent={}, status={}, elapsed={}ms",
                    task.getTaskId(), task.getAssignedAgentId(), task.getStatus(), elapsed);
        } catch (Exception e) {
            task.setStatus("FAILED");
            task.setErrorMsg("Remote agent call failed: " + e.getMessage());
            task.setCompletedAt(java.time.Instant.now().toString());
            if (task.getAssignedAgentId() != null) {
                agentRegistry.adjustLoad(task.getAssignedAgentId(), -1);
            }
            log.error("Remote task failed: taskId={}, callback={}", task.getTaskId(), callbackUrl, e);
        }
    }

    // --- LLM 规划 ---

    private List<AgentTask> generateTasksWithLLM(String userIntent, Map<String, Object> context,
                                                  String planId, String sessionId) throws Exception {
        String agentDescriptions = agentRegistry.getAllAgents().stream()
                .map(a -> "- " + a.getCapability() + " (id=" + a.getAgentId() + "): " + a.getDescription())
                .collect(Collectors.joining("\n"));

        String systemPrompt = "你是一个任务规划智能体。根据用户需求，从以下可用子智能体中选择合适的编排执行计划。\n" +
                "可用子智能体:\n" + agentDescriptions + "\n\n" +
                "请输出严格的JSON格式（不要输出其他内容）:\n" +
                "{\"steps\":[{\"id\":\"step1\",\"agent\":\"capability_name\",\"input\":{},\"depends_on\":[]}]}\n" +
                "depends_on 是前置步骤的 id 列表。没有依赖则为空数组。";

        String userMessage = "用户需求: " + userIntent;
        if (context != null && !context.isEmpty()) {
            userMessage += "\n上下文数据: " + objectMapper.writeValueAsString(context);
        }

        String rawResponse = callLLM(systemPrompt, userMessage);
        return parsePlanFromLLM(rawResponse, planId, sessionId);
    }

    private String callLLM(String systemPrompt, String userMessage) throws Exception {
        Map<String, Object> systemMsg = new LinkedHashMap<>();
        systemMsg.put("role", "system");
        systemMsg.put("content", systemPrompt);

        Map<String, Object> userMsg = new LinkedHashMap<>();
        userMsg.put("role", "user");
        userMsg.put("content", userMessage);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", llmModel);
        body.put("messages", Arrays.asList(systemMsg, userMsg));
        body.put("temperature", 0.3);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", "Bearer " + llmApiKey);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
        ResponseEntity<Map> response = restTemplate.exchange(llmApiUrl, HttpMethod.POST, entity, Map.class);

        List<Map<String, Object>> choices = (List<Map<String, Object>>) response.getBody().get("choices");
        Map<String, Object> message = (Map<String, Object>) choices.get(0).get("message");
        return (String) message.get("content");
    }

    private List<AgentTask> parsePlanFromLLM(String raw, String planId, String sessionId) throws Exception {
        String cleaned = raw.trim();
        if (cleaned.startsWith("```json")) cleaned = cleaned.substring(7);
        else if (cleaned.startsWith("```")) cleaned = cleaned.substring(3);
        if (cleaned.endsWith("```")) cleaned = cleaned.substring(0, cleaned.length() - 3);
        cleaned = cleaned.trim();

        Map<String, Object> planJson = objectMapper.readValue(cleaned, new TypeReference<Map<String, Object>>() {});
        List<Map<String, Object>> steps = (List<Map<String, Object>>) planJson.get("steps");

        List<AgentTask> tasks = new ArrayList<>();
        for (Map<String, Object> step : steps) {
            AgentTask task = new AgentTask();
            task.setTaskId((String) step.getOrDefault("id", UUID.randomUUID().toString()));
            task.setPlanId(planId);
            task.setSessionId(sessionId);
            task.setCapability((String) step.get("agent"));
            task.setInput((Map<String, Object>) step.getOrDefault("input", new LinkedHashMap<>()));
            task.setDependsOn((List<String>) step.getOrDefault("depends_on", Collections.emptyList()));
            tasks.add(task);
        }
        return tasks;
    }

    // --- Auto pipeline (from sub-agent self-declaration) ---

    /**
     * 根据注册子智能体的能力声明自动构建执行管道。
     * 通过 getRequiredCapabilities() 构建依赖图，getContextKeys() 映射用户 context。
     */
    private List<AgentTask> buildAutoPipeline(String planId, String sessionId, Map<String, Object> context) {
        Map<String, String> capabilityToTaskId = new LinkedHashMap<>();
        List<AgentRegistration> allAgents = agentRegistry.getAllAgents();

        int idx = 1;
        for (AgentRegistration reg : allAgents) {
            String taskId = "step-" + idx++;
            capabilityToTaskId.put(reg.getCapability(), taskId);
        }

        List<AgentTask> tasks = new ArrayList<>();
        for (AgentRegistration reg : allAgents) {
            String taskId = capabilityToTaskId.get(reg.getCapability());

            AgentTask task = new AgentTask();
            task.setTaskId(taskId);
            task.setPlanId(planId);
            task.setSessionId(sessionId);
            task.setCapability(reg.getCapability());

            Map<String, Object> input = new LinkedHashMap<>();
            List<String> contextKeys = reg.getContextKeys();
            if (contextKeys != null && !contextKeys.isEmpty() && context != null) {
                for (String key : contextKeys) {
                    Object value = context.get(key);
                    if (value != null) {
                        input.put(key, value.toString());
                    }
                }
            }
            task.setInput(input);

            List<String> deps = new ArrayList<>();
            List<String> reqCaps = reg.getRequiredCapabilities();
            if (reqCaps != null) {
                for (String reqCap : reqCaps) {
                    String depTaskId = capabilityToTaskId.get(reqCap);
                    if (depTaskId != null) {
                        deps.add(depTaskId);
                    }
                }
            }
            task.setDependsOn(deps.isEmpty() ? Collections.<String>emptyList() : deps);
            tasks.add(task);
        }

        return tasks;
    }

    // --- Helper methods ---

    private boolean hasPendingTasks(AgentPlan plan) {
        return plan.getTasks().stream()
                .anyMatch(t -> "PENDING".equals(t.getStatus()) || "DISPATCHED".equals(t.getStatus())
                        || "BIDDING".equals(t.getStatus()) || "RUNNING".equals(t.getStatus()));
    }

    private List<AgentTask> findReadyTasks(AgentPlan plan) {
        Map<String, String> taskStatuses = new HashMap<>();
        for (AgentTask t : plan.getTasks()) {
            taskStatuses.put(t.getTaskId(), t.getStatus());
        }

        return plan.getTasks().stream()
                .filter(t -> "PENDING".equals(t.getStatus()))
                .filter(t -> {
                    if (t.getDependsOn() == null || t.getDependsOn().isEmpty()) return true;
                    return t.getDependsOn().stream().allMatch(depId -> "SUCCESS".equals(taskStatuses.get(depId)));
                })
                .collect(Collectors.toList());
    }

    private SubAgent findSubAgent(String agentId) {
        return subAgents.stream()
                .filter(a -> a.getAgentId().equals(agentId))
                .findFirst().orElse(null);
    }

    private Map<String, Object> aggregateResults(AgentPlan plan) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (AgentTask task : plan.getTasks()) {
            if (task.getOutput() != null) {
                result.put(task.getTaskId(), task.getOutput());
            }
        }
        return result;
    }

    /**
     * 将前置依赖任务的输出注入到当前任务的 input 中。
     * 通过前置任务的 SubAgent.getOutputKey() 确定注入字段名。
     */
    private void injectDependencies(AgentPlan plan, AgentTask task) {
        if (task.getDependsOn() == null || task.getDependsOn().isEmpty()) {
            return;
        }
        Map<String, Object> input = task.getInput() != null
                ? new LinkedHashMap<>(task.getInput()) : new LinkedHashMap<>();
        input.put("session_id", plan.getSessionId());

        for (String depId : task.getDependsOn()) {
            AgentTask dep = plan.getTasks().stream()
                    .filter(t -> depId.equals(t.getTaskId())).findFirst().orElse(null);
            if (dep != null && dep.getOutput() != null) {
                AgentRegistration depReg = agentRegistry.getAllAgents().stream()
                        .filter(a -> a.getCapability().equals(dep.getCapability()))
                        .findFirst().orElse(null);
                String outputKey = (depReg != null && depReg.getOutputKey() != null)
                        ? depReg.getOutputKey() : dep.getCapability();
                input.put(outputKey, dep.getOutput());
            }
        }
        task.setInput(input);
    }

}
