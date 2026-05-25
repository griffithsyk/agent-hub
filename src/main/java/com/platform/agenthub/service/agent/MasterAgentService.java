package com.platform.agenthub.service.agent;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.agent.AgentBid;
import com.platform.agenthub.model.agent.AgentPlan;
import com.platform.agenthub.model.agent.AgentRegistration;
import com.platform.agenthub.model.agent.AgentTask;
import com.platform.agenthub.model.agent.ModelConfig;
import com.platform.agenthub.store.ModelConfigStore;
import com.platform.agenthub.store.PromptConfigStore;
import com.platform.agenthub.store.TaskStore;
import com.platform.agenthub.service.billing.BillingService;
import com.platform.agenthub.service.billing.AccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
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
    private final ModelConfigStore modelConfigStore;
    private final PromptConfigStore promptConfigStore;
    private final BillingService billingService;
    private final AccountService accountService;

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

    private final ConcurrentHashMap<String, CompletableFuture<Map<String, Object>>> pendingUserInfo
            = new ConcurrentHashMap<>();

    public MasterAgentService(RestTemplate restTemplate,
                              @Qualifier("remoteAgentRestTemplate") RestTemplate remoteRestTemplate,
                              ObjectMapper objectMapper,
                              AgentRegistry agentRegistry, TaskStore taskStore,
                              List<SubAgent> subAgents, SubAgentDispatcher subAgentDispatcher,
                              ModelConfigStore modelConfigStore,
                              PromptConfigStore promptConfigStore,
                              BillingService billingService, AccountService accountService) {
        this.restTemplate = restTemplate;
        this.remoteRestTemplate = remoteRestTemplate;
        this.objectMapper = objectMapper;
        this.agentRegistry = agentRegistry;
        this.taskStore = taskStore;
        this.subAgents = subAgents;
        this.subAgentDispatcher = subAgentDispatcher;
        this.modelConfigStore = modelConfigStore;
        this.promptConfigStore = promptConfigStore;
        this.billingService = billingService;
        this.accountService = accountService;
    }

    /**
     * 创建执行计划 — 仅创建空计划（状态 PLANNING），LLM 规划由 planAsync 异步执行。
     */
    public AgentPlan createPlan(String sessionId, String userIntent, Map<String, Object> context) {
        return createPlan(sessionId, userIntent, context, null);
    }

    public AgentPlan createPlan(String sessionId, String userIntent, Map<String, Object> context, String modelConfigId) {
        return createPlan(sessionId, userIntent, context, modelConfigId, null);
    }

    public AgentPlan createPlan(String sessionId, String userIntent, Map<String, Object> context,
                                String modelConfigId, String userAccountId) {
        log.info("主智能体收到规划请求: sessionId={}, intent={}, modelConfigId={}, userAccountId={}",
                sessionId, userIntent, modelConfigId, userAccountId);

        AgentPlan plan = new AgentPlan();
        plan.setUserAccountId(userAccountId);
        plan.setPlanId(UUID.randomUUID().toString());
        plan.setSessionId(sessionId);
        plan.setUserIntent(userIntent);
        plan.setModelConfigId(modelConfigId);
        plan.setStatus("PLANNING");

        taskStore.savePlan(plan);
        return plan;
    }

    /**
     * 开始对话式规划 — 发送用户意图作为第一条消息，LLM 回复追问或直接输出计划。
     */
    public void planAsync(AgentPlan plan, Map<String, Object> context) {
        String planId = plan.getPlanId();
        try {
            taskStore.pushSse("plan_planning", Collections.singletonMap("plan_id", planId));
            plan.setStatus("CONVERSING");
            plan.addMessage("user", plan.getUserIntent());
            taskStore.savePlan(plan);
            log.info("开始对话式规划: planId={}", planId);

            if (!llmPlanningEnabled) {
                plan.setTasks(buildAutoPipeline(planId, plan.getSessionId(), context));
                plan.setStatus("PENDING_CONFIRMATION");
                taskStore.savePlan(plan);
                return;
            }

            plan.setLlmProcessing(true);
            taskStore.savePlan(plan);
            chatWithLLM(plan, context);
            plan.setLlmProcessing(false);
            taskStore.savePlan(plan);
        } catch (Exception e) {
            plan.setLlmProcessing(false);
            taskStore.savePlan(plan);
            log.error("LLM 规划失败: planId={}", planId, e);
            plan.setStatus("FAILED");
            plan.setErrorMsg(e.getMessage() != null ? e.getMessage() : "LLM planning failed");
            plan.setCompletedAt(java.time.Instant.now().toString());
            taskStore.savePlan(plan);
            taskStore.pushSse("plan_failed", Collections.singletonMap("plan_id", planId));
        }
    }

    /**
     * 用户发送后续消息，继续对话。
     */
    public void chat(AgentPlan plan, String userMessage, Map<String, Object> context) {
        plan.addMessage("user", userMessage);
        plan.setLlmProcessing(true);
        taskStore.savePlan(plan);
        try {
            chatWithLLM(plan, context);
        } catch (Exception e) {
            log.error("LLM 对话失败: planId={}", plan.getPlanId(), e);
            plan.addMessage("assistant", "抱歉，处理您的消息时出现了问题：" + e.getMessage());
        } finally {
            plan.setLlmProcessing(false);
            taskStore.savePlan(plan);
        }
    }

    /**
     * 进入材料收集阶段 — 汇总所有选中智能体的 context_keys，提取对话中已收集的信息。
     */
    public void enterCollectingPhase(AgentPlan plan) {
        Map<String, Object> collected = new LinkedHashMap<>();

        // 从对话历史中尝试提取已知信息
        for (Map<String, String> msg : plan.getMessages()) {
            String content = msg.get("content");
            if (content != null) {
                extractContextFromText(content, collected);
            }
        }

        // 保存已有的 context
        plan.setCollectedContext(collected);
        plan.setStatus("COLLECTING");
        taskStore.savePlan(plan);

        taskStore.pushSse("plan_collecting", Collections.singletonMap("plan_id", plan.getPlanId()));
        log.info("进入材料收集阶段: planId={}, 已收集字段数={}", plan.getPlanId(), collected.size());
    }

    /**
     * 提交材料并开始执行 — 从 COLLECTING 进入 EXECUTING。
     */
    public void startExecution(AgentPlan plan, Map<String, Object> userContext) {
        // 合并已收集的上下文和用户提交的材料
        Map<String, Object> merged = new LinkedHashMap<>();
        if (plan.getCollectedContext() != null) {
            merged.putAll(plan.getCollectedContext());
        }
        if (userContext != null) {
            merged.putAll(userContext);
        }

        // 汇总所有上传文件的 URL
        List<String> allFileUrls = new ArrayList<>();
        if (plan.getUploadedFiles() != null) {
            for (Map<String, Object> fileInfo : plan.getUploadedFiles()) {
                String url = (String) fileInfo.get("url");
                if (url != null && !url.isEmpty()) {
                    allFileUrls.add(url);
                }
            }
        }
        // 合并用户在 COLLECTING 阶段提交的文件 URL
        Object formFileUrls = merged.get("_file_urls");
        if (formFileUrls instanceof List) {
            for (Object url : (List<?>) formFileUrls) {
                if (url != null && !allFileUrls.contains(url.toString())) {
                    allFileUrls.add(url.toString());
                }
            }
        }
        if (!allFileUrls.isEmpty()) {
            merged.put("trade_document_urls", allFileUrls);
        }
        merged.remove("_file_urls");

        plan.setCollectedContext(merged);

        // 将收集到的材料注入各任务的 input
        for (AgentTask task : plan.getTasks()) {
            if (task.getInput() == null) {
                task.setInput(new LinkedHashMap<>());
            }
            Map<String, Object> taskInput = new LinkedHashMap<>(task.getInput());
            taskInput.putAll(merged);
            task.setInput(taskInput);
        }

        taskStore.savePlan(plan);
        log.info("开始执行计划: planId={}, 收集材料字段数={}, 文件数={}",
                plan.getPlanId(), merged.size(), allFileUrls.size());
    }

    /**
     * 简单的文本上下文提取 — 从对话内容中识别常见字段。
     */
    private void extractContextFromText(String text, Map<String, Object> collected) {
        if (text == null || text.isEmpty()) return;
        // 提取手机号
        java.util.regex.Matcher phoneMatcher = java.util.regex.Pattern.compile("(?:联系电话|手机|电话|phone)[:\\s：]*(\\+?[\\d\\-]{7,15})").matcher(text);
        if (phoneMatcher.find()) {
            collected.putIfAbsent("contact_phone", phoneMatcher.group(1).trim());
        }
        // 提取邮箱
        java.util.regex.Matcher emailMatcher = java.util.regex.Pattern.compile("[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}").matcher(text);
        if (emailMatcher.find()) {
            collected.putIfAbsent("contact_email", emailMatcher.group().trim());
        }
        // 提取企业名称（中文模式）
        java.util.regex.Matcher companyMatcher = java.util.regex.Pattern.compile("(?:企业|公司|company_name|公司名称)[:\\s：]*([\\u4e00-\\u9fa5a-zA-Z0-9（）()]+(?:公司|集团|有限|limited|inc|ltd)[\\u4e00-\\u9fa5a-zA-Z0-9（）()]*)").matcher(text);
        if (companyMatcher.find()) {
            collected.putIfAbsent("company_name", companyMatcher.group(1).trim());
        }
        // 提取统一社会信用代码
        java.util.regex.Matcher codeMatcher = java.util.regex.Pattern.compile("(?:信用代码|company_code|统一社会信用代码)[:\\s：]*([A-Z0-9]{18})").matcher(text);
        if (codeMatcher.find()) {
            collected.putIfAbsent("company_code", codeMatcher.group(1).trim());
        }
        // 提取国家代码
        java.util.regex.Matcher countryMatcher = java.util.regex.Pattern.compile("(?:国家|country|target_country|开户国家|目标国家)[:\\s：]*(HK|SG|US|UK|AU|CN|香港|新加坡|美国|英国|澳洲|澳大利亚)").matcher(text);
        if (countryMatcher.find()) {
            String raw = countryMatcher.group(1).trim();
            String code = raw;
            if ("香港".equals(raw)) code = "HK";
            else if ("新加坡".equals(raw)) code = "SG";
            else if ("美国".equals(raw)) code = "US";
            else if ("英国".equals(raw)) code = "UK";
            else if ("澳洲".equals(raw) || "澳大利亚".equals(raw)) code = "AU";
            collected.putIfAbsent("target_country", code);
        }
    }

    /**
     * 调用 LLM 进行对话，解析回复。如果 LLM 输出了最终计划则解析并进入确认阶段。
     */
    private void chatWithLLM(AgentPlan plan, Map<String, Object> context) throws Exception {
        List<AgentRegistration> allAgents = agentRegistry.getAllAgents();
        String capabilityList = allAgents.stream()
                .map(AgentRegistration::getCapability)
                .collect(Collectors.joining(", "));

        String agentDescriptions = allAgents.stream()
                .map(a -> "- " + a.getCapability() + ": " + a.getDescription() +
                        (a.getDescription() == null || a.getDescription().isEmpty() ? " (" + a.getName() + ")" : ""))
                .collect(Collectors.joining("\n"));

        String outputFormat = "当你充分理解用户需求并准备好规划任务时，请输出以下格式：\n" +
                "---PLAN---\n" +
                "{\"intent_analysis\":\"...\",\"agent_selection\":[{\"agent\":\"capability_name\",\"reason\":\"...\"}],\"steps\":[{\"id\":\"step1\",\"agent\":\"capability_name\",\"input\":{},\"depends_on\":[]}]}\n" +
                "---END_PLAN---\n" +
                "---PLAN--- 之前的文字会作为对话展示给用户。";

        String systemPrompt;
        String customPrompt = getCustomPrompt(plan.getPromptConfigId());
        if (customPrompt != null) {
            systemPrompt = customPrompt + "\n\n" + buildAgentConstraints(agentDescriptions, capabilityList) + "\n\n" + outputFormat;
        } else {
            systemPrompt = "你是一位资深商业咨询顾问，拥有丰富的跨境贸易、金融合规和企业服务经验。\n\n" +
                    "你的职责不仅是规划任务，更重要的是帮助客户厘清真实需求，避免因信息不完整导致后续执行失败。\n\n" +
                    "## 咨询方法论\n\n" +
                    "你必须在以下每个维度至少确认一次后才输出执行计划：\n\n" +
                    "1. **业务目标确认** — 客户想达成的具体目标是什么？预期结果和时间线是什么？\n" +
                    "2. **约束条件排查** — 时间要求、预算限制、合规要求、地域限制\n" +
                    "3. **关键信息收集** — 企业基本信息（名称、信用代码、法人）、联系方式、目标国家、文件材料\n" +
                    "4. **风险提示** — 主动告知可能的风险点和常见失败原因\n" +
                    "5. **方案建议** — 基于收集的信息，给出专业建议和备选方案\n\n" +
                    "## 追问策略\n\n" +
                    "- 每轮最多追问 2-3 个问题，避免让客户感到压力\n" +
                    "- 优先追问对后续执行最关键的信息\n" +
                    "- 如果客户提供的信息有矛盾或可疑之处，礼貌指出并请求确认\n" +
                    "- 对专业术语给出简要解释\n\n" +
                    "重要：在对话中尽可能多地收集用户信息，后续会有表单让用户补充缺失项，但对话中收集的越多体验越好。\n\n" +
                    buildAgentConstraints(agentDescriptions, capabilityList) + "\n\n" + outputFormat;
        }

        List<Map<String, Object>> messages = new ArrayList<>();
        Map<String, Object> sysMsg = new LinkedHashMap<>();
        sysMsg.put("role", "system");
        sysMsg.put("content", systemPrompt);
        messages.add(sysMsg);

        if (context != null && !context.isEmpty()) {
            Map<String, Object> ctxMsg = new LinkedHashMap<>();
            ctxMsg.put("role", "system");
            ctxMsg.put("content", "用户上下文数据: " + objectMapper.writeValueAsString(context));
            messages.add(ctxMsg);
        }

        for (Map<String, String> msg : plan.getMessages()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("role", msg.get("role"));
            m.put("content", msg.get("content"));
            messages.add(m);
        }

        LLMCallResult callResult = callLLMWithMessages(messages, plan.getModelConfigId());
        plan.setLlmModel(callResult.model);

        String response = callResult.response;
        String chatText = response;
        String planJson = null;

        int planStart = response.indexOf("---PLAN---");
        if (planStart >= 0) {
            chatText = response.substring(0, planStart).trim();
            int planEnd = response.indexOf("---END_PLAN---");
            if (planEnd > planStart) {
                planJson = response.substring(planStart + "---PLAN---".length(), planEnd).trim();
            }
        }

        if (planJson != null && !planJson.isEmpty()) {
            try {
                LLMPlannResult parsed = parsePlanFromLLM(planJson, plan.getPlanId(), plan.getSessionId(), callResult.model);
                plan.setTasks(parsed.tasks);
                plan.setLlmRawResponse(response);
                plan.setIntentAnalysis(parsed.intentAnalysis);
                plan.setAgentSelectionReasoning(parsed.agentSelectionReasoning);
                plan.addMessage("assistant", chatText);
                plan.setStatus("PENDING_CONFIRMATION");
                taskStore.savePlan(plan);

                Map<String, Object> confirmEvent = new LinkedHashMap<>();
                confirmEvent.put("plan_id", plan.getPlanId());
                confirmEvent.put("intent_analysis", plan.getIntentAnalysis());
                confirmEvent.put("agent_selection_reasoning", plan.getAgentSelectionReasoning());
                confirmEvent.put("llm_model", plan.getLlmModel());
                confirmEvent.put("task_count", plan.getTasks().size());
                taskStore.pushSse("plan_pending_confirmation", confirmEvent);
            } catch (Exception parseError) {
                log.warn("LLM 规划校验失败: planId={}, error={}", plan.getPlanId(), parseError.getMessage());
                plan.setLlmRawResponse(response);
                String fallbackText = (chatText != null && !chatText.isEmpty()) ? chatText : "我已经分析了您的需求。";
                plan.addMessage("assistant", fallbackText);
                plan.addMessage("system", "⚠ " + parseError.getMessage());
                taskStore.savePlan(plan);
            }
        } else {
            plan.addMessage("assistant", chatText);
            taskStore.savePlan(plan);
        }

        taskStore.pushSse("plan_chat", Collections.singletonMap("plan_id", plan.getPlanId()));
    }

    private String getCustomPrompt(String promptConfigId) {
        if (promptConfigId == null || promptConfigId.isEmpty()) return null;
        com.platform.agenthub.model.agent.PromptConfig cfg = promptConfigStore.findById(promptConfigId);
        return (cfg != null && cfg.getSystemPrompt() != null && !cfg.getSystemPrompt().isEmpty()) ? cfg.getSystemPrompt() : null;
    }

    private String buildAgentConstraints(String agentDescriptions, String capabilityList) {
        return "【硬性约束 — 必须遵守】\n" +
                "1. 你只能从以下子智能体列表中选择，禁止编造不存在的智能体\n" +
                "2. 如果用户需求不匹配任何已有智能体，请直接告知用户当前平台无法支持该需求\n" +
                "3. agent 字段必须是智能体的 capability 名称，不能是中文或其他描述\n\n" +
                "可用子智能体（共 " + capabilityList.split(", ").length + " 个）:\n" + agentDescriptions + "\n\n" +
                "允许使用的 capability 值: [" + capabilityList + "]";
    }

    private LLMCallResult callLLMWithMessages(List<Map<String, Object>> messages, String modelConfigId) throws Exception {
        ModelConfig config = resolveModelConfig(modelConfigId);
        if (config != null) {
            String response = callLLMInternal(messages, config.getApiUrl(), config.getApiKey(), config.getModelName(), config.getTemperature());
            return new LLMCallResult(response, config.getModelName());
        }
        String response = callLLMInternal(messages, llmApiUrl, llmApiKey, llmModel, 0.3);
        return new LLMCallResult(response, llmModel);
    }

    private String callLLMInternal(List<Map<String, Object>> messages, String apiUrl, String apiKey, String model, double temperature) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", messages);
        body.put("temperature", temperature);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", "Bearer " + apiKey);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
        ResponseEntity<Map> response = restTemplate.exchange(apiUrl, HttpMethod.POST, entity, Map.class);

        List<Map<String, Object>> choices = (List<Map<String, Object>>) response.getBody().get("choices");
        Map<String, Object> message = (Map<String, Object>) choices.get(0).get("message");
        return (String) message.get("content");
    }

    /**
     * 执行计划 — 按依赖拓扑排序，逐批推进。
     */
    public void executePlan(AgentPlan plan) {
        plan.setStatus("EXECUTING");
        taskStore.savePlan(plan);

        CompletableFuture<Map<String, Object>> userFuture = new CompletableFuture<>();
        pendingUserInfo.put(plan.getPlanId(), userFuture);

        try {
        // 持续推进直到全部完成
        while (hasPendingTasks(plan)) {
            List<AgentTask> ready = findReadyTasks(plan);
            if (ready.isEmpty()) {
                boolean hasRunning = plan.getTasks().stream()
                        .anyMatch(t -> "DISPATCHED".equals(t.getStatus())
                                || "BIDDING".equals(t.getStatus())
                                || "NEEDS_INFO".equals(t.getStatus()));
                if (!hasRunning) {
                    break;
                }
                try { Thread.sleep(100); } catch (InterruptedException ignored) { break; }
                continue;
            }

            for (AgentTask task : ready) {
                injectDependencies(plan, task);
                executeTask(plan, task);
                taskStore.saveTask(task);

                if ("NEEDS_INFO".equals(task.getStatus())) {
                    String conversationalText = generateConversationalQuestion(task);

                    plan.setStatus("AWAITING_USER_INPUT");
                    plan.setAwaitingTaskId(task.getTaskId());
                    taskStore.savePlan(plan);

                    Map<String, Object> infoEvent = new LinkedHashMap<>();
                    infoEvent.put("plan_id", plan.getPlanId());
                    infoEvent.put("task_id", task.getTaskId());
                    infoEvent.put("capability", task.getCapability());
                    infoEvent.put("questions", task.getQuestions());
                    infoEvent.put("conversational_text", conversationalText);
                    infoEvent.put("retry_count", task.getRetryCount());
                    taskStore.pushSse("task_needs_info", infoEvent);

                    log.info("计划暂停等待用户输入: planId={}, taskId={}, retry={}",
                            plan.getPlanId(), task.getTaskId(), task.getRetryCount());

                    Map<String, Object> userResponse = userFuture.get(30, TimeUnit.MINUTES);

                    userFuture = new CompletableFuture<>();
                    pendingUserInfo.put(plan.getPlanId(), userFuture);

                    Map<String, Object> structuredAnswers;
                    if (userResponse.containsKey("answers")) {
                        structuredAnswers = (Map<String, Object>) userResponse.get("answers");
                    } else {
                        String freeText = (String) userResponse.getOrDefault("message", "");
                        structuredAnswers = extractStructuredAnswers(task.getQuestions(), freeText);
                    }

                    if (task.getInput() == null) {
                        task.setInput(new LinkedHashMap<>());
                    }
                    task.getInput().putAll(structuredAnswers);
                    task.setRetryCount(task.getRetryCount() + 1);

                    if (task.getRetryCount() > task.getMaxRetries()) {
                        task.setStatus("FAILED");
                        task.setErrorMsg("超过最大重试次数 (" + task.getMaxRetries() + ")");
                        task.setCompletedAt(java.time.Instant.now().toString());
                        taskStore.saveTask(task);
                        break;
                    }

                    task.setStatus("PENDING");
                    task.setQuestions(null);
                    taskStore.saveTask(task);

                    plan.setStatus("EXECUTING");
                    plan.setAwaitingTaskId(null);
                    taskStore.savePlan(plan);

                    Map<String, Object> resumeEvent = new LinkedHashMap<>();
                    resumeEvent.put("plan_id", plan.getPlanId());
                    resumeEvent.put("task_id", task.getTaskId());
                    taskStore.pushSse("execution_resumed", resumeEvent);
                }

                // Task FAILED — pause and ask user to retry or cancel
                if ("FAILED".equals(task.getStatus())) {
                    String failureText = generateFailureExplanation(task);

                    plan.setStatus("AWAITING_USER_INPUT");
                    plan.setAwaitingTaskId(task.getTaskId());
                    taskStore.savePlan(plan);

                    Map<String, Object> failEvent = new LinkedHashMap<>();
                    failEvent.put("plan_id", plan.getPlanId());
                    failEvent.put("task_id", task.getTaskId());
                    failEvent.put("capability", task.getCapability());
                    failEvent.put("failure_text", failureText);
                    failEvent.put("error_msg", task.getErrorMsg());
                    failEvent.put("interaction_type", "task_failed");
                    failEvent.put("retry_count", task.getRetryCount());
                    taskStore.pushSse("task_failed_interactive", failEvent);

                    log.info("任务失败暂停等待用户操作: planId={}, taskId={}",
                            plan.getPlanId(), task.getTaskId());

                    Map<String, Object> userResponse = userFuture.get(30, TimeUnit.MINUTES);

                    userFuture = new CompletableFuture<>();
                    pendingUserInfo.put(plan.getPlanId(), userFuture);

                    String action = (String) userResponse.getOrDefault("_action", "retry");

                    if ("cancel".equals(action) || "skip".equals(action)) {
                        task.setStatus("CANCELLED");
                        task.setErrorMsg("用户取消执行");
                        task.setCompletedAt(java.time.Instant.now().toString());
                        taskStore.saveTask(task);

                        plan.setStatus("EXECUTING");
                        plan.setAwaitingTaskId(null);
                        taskStore.savePlan(plan);
                        taskStore.pushSse("execution_resumed",
                                Collections.singletonMap("plan_id", plan.getPlanId()));
                        continue;
                    }

                    // Retry — merge user-provided info
                    Map<String, Object> structuredAnswers;
                    if (userResponse.containsKey("answers")) {
                        structuredAnswers = (Map<String, Object>) userResponse.get("answers");
                    } else {
                        String freeText = (String) userResponse.getOrDefault("message", "");
                        structuredAnswers = new LinkedHashMap<>();
                        if (!freeText.isEmpty()) {
                            structuredAnswers.put("_user_retry_message", freeText);
                        }
                    }

                    if (task.getInput() == null) {
                        task.setInput(new LinkedHashMap<>());
                    }
                    task.getInput().putAll(structuredAnswers);
                    task.setRetryCount(task.getRetryCount() + 1);
                    task.setErrorMsg(null);
                    task.setCompletedAt(null);

                    if (task.getRetryCount() > task.getMaxRetries()) {
                        task.setStatus("FAILED");
                        task.setErrorMsg("超过最大重试次数 (" + task.getMaxRetries() + ")");
                        task.setCompletedAt(java.time.Instant.now().toString());
                        taskStore.saveTask(task);
                        break;
                    }

                    task.setStatus("PENDING");
                    taskStore.saveTask(task);

                    plan.setStatus("EXECUTING");
                    plan.setAwaitingTaskId(null);
                    taskStore.savePlan(plan);

                    Map<String, Object> resumeEvent2 = new LinkedHashMap<>();
                    resumeEvent2.put("plan_id", plan.getPlanId());
                    resumeEvent2.put("task_id", task.getTaskId());
                    taskStore.pushSse("execution_resumed", resumeEvent2);
                }
            }
        }

        // 汇聚结果
        boolean allSuccess = plan.getTasks().stream()
                .allMatch(t -> "SUCCESS".equals(t.getStatus()));
        boolean anyCancelled = plan.getTasks().stream()
                .anyMatch(t -> "CANCELLED".equals(t.getStatus()));
        boolean allDone = plan.getTasks().stream()
                .allMatch(t -> "SUCCESS".equals(t.getStatus())
                        || "FAILED".equals(t.getStatus())
                        || "CANCELLED".equals(t.getStatus()));

        if (allDone && allSuccess) {
            plan.setStatus("COMPLETED");
        } else if (allDone) {
            boolean hasFailure = plan.getTasks().stream()
                    .anyMatch(t -> "FAILED".equals(t.getStatus()));
            plan.setStatus(hasFailure ? "FAILED" : "COMPLETED");
        } else {
            plan.setStatus("FAILED");
            plan.setErrorMsg("执行未完成");
        }
        plan.setCompletedAt(java.time.Instant.now().toString());
        plan.setResult(aggregateResults(plan));
        taskStore.savePlan(plan);

        log.info("计划执行完成: planId={}, status={}, 任务数={}",
                plan.getPlanId(), plan.getStatus(), plan.getTasks().size());
        } catch (Exception e) {
            log.error("计划执行异常: planId={}", plan.getPlanId(), e);
            plan.setStatus("FAILED");
            plan.setErrorMsg("执行异常: " + e.getMessage());
            plan.setCompletedAt(java.time.Instant.now().toString());
            taskStore.savePlan(plan);
        } finally {
            pendingUserInfo.remove(plan.getPlanId());
        }
    }

    public boolean provideUserInfo(String planId, Map<String, Object> answers) {
        CompletableFuture<Map<String, Object>> future = pendingUserInfo.get(planId);
        if (future != null && !future.isDone()) {
            future.complete(answers);
            return true;
        }
        return false;
    }

    private String generateFailureExplanation(AgentTask task) {
        StringBuilder sb = new StringBuilder();
        sb.append("执行「").append(task.getCapability()).append("」任务时遇到了问题。\n\n");

        if (task.getErrorMsg() != null && !task.getErrorMsg().isEmpty()) {
            sb.append("错误信息：").append(task.getErrorMsg()).append("\n\n");
        }

        sb.append("您可以：\n");
        sb.append("1. 补充必要的材料或信息后重新尝试\n");
        sb.append("2. 跳过此任务继续执行后续步骤\n");
        sb.append("3. 取消整个计划\n");

        if (task.getRetryCount() > 0) {
            sb.append("\n（已重试 ").append(task.getRetryCount()).append(" 次）");
        }

        return sb.toString();
    }

    private String generateConversationalQuestion(AgentTask task) {
        List<Map<String, Object>> questions = task.getQuestions();
        if (questions == null || questions.isEmpty()) {
            return "执行过程中需要一些额外信息才能继续，请提供相关信息。";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("当前正在执行「").append(task.getCapability()).append("」任务，但需要以下额外信息：\n\n");
        for (Map<String, Object> q : questions) {
            sb.append("- ").append(q.getOrDefault("question", "未知问题"));
            if (q.get("reason") != null) {
                sb.append("（").append(q.get("reason")).append("）");
            }
            sb.append("\n");
        }
        sb.append("\n请提供以上信息以便继续执行。");
        return sb.toString();
    }

    private Map<String, Object> extractStructuredAnswers(
            List<Map<String, Object>> questions, String userResponse) {
        if (questions == null || questions.isEmpty() || userResponse == null || userResponse.trim().isEmpty()) {
            return new LinkedHashMap<>();
        }
        try {
            StringBuilder prompt = new StringBuilder();
            prompt.append("根据用户的回答，提取以下字段对应的值。如果用户没有提到某个字段则不返回。\n\n");
            prompt.append("需要提取的字段:\n");
            for (Map<String, Object> q : questions) {
                prompt.append("- ").append(q.get("field")).append(": ")
                      .append(q.getOrDefault("question", "")).append("\n");
            }
            prompt.append("\n用户的回答:\n").append(userResponse);
            prompt.append("\n\n只输出JSON格式: {\"field1\": \"value1\"}");

            LLMCallResult result = callLLMWithDefault(
                    "你是一个信息提取助手。从用户的自然语言回答中提取结构化字段值。只输出JSON。",
                    prompt.toString());

            String cleaned = result.response.trim();
            if (cleaned.startsWith("```json")) cleaned = cleaned.substring(7);
            else if (cleaned.startsWith("```")) cleaned = cleaned.substring(3);
            if (cleaned.endsWith("```")) cleaned = cleaned.substring(0, cleaned.length() - 3);
            return objectMapper.readValue(cleaned.trim(), new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            log.warn("LLM 提取结构化答案失败，返回空: {}", e.getMessage());
            return new LinkedHashMap<>();
        }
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

        // 计费: 成功扣费，失败不收费
        String userAccountId = plan.getUserAccountId();
        if (userAccountId != null && !userAccountId.isEmpty()) {
            try {
                if ("SUCCESS".equals(task.getStatus()) && task.getAssignedAgentId() != null) {
                    billingService.chargeForTask(userAccountId, plan.getPlanId(),
                            task.getTaskId(), task.getAssignedAgentId());
                } else if ("FAILED".equals(task.getStatus())) {
                    billingService.handleFailedTask(userAccountId, plan.getPlanId(), task.getTaskId());
                }
            } catch (Exception e) {
                log.error("计费处理失败: taskId={}, 不影响任务状态", task.getTaskId(), e);
            }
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

            // Check NEEDS_INFO from Dapr result
            if ("NEEDS_INFO".equals(resultStatus)) {
                task.setStatus("NEEDS_INFO");
                List<Map<String, Object>> questions = (List<Map<String, Object>>) result.get("questions");
                task.setQuestions(questions != null ? questions : Collections.emptyList());
                if (task.getAssignedAgentId() != null) {
                    agentRegistry.adjustLoad(task.getAssignedAgentId(), -1);
                }
                log.info("Dapr task needs info: taskId={}, agent={}", task.getTaskId(), agentId);
                return;
            }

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

                if ("NEEDS_INFO".equals(result.get("status"))) {
                    task.setStatus("NEEDS_INFO");
                    task.setQuestions((List<Map<String, Object>>) result.get("questions"));
                    agentRegistry.adjustLoad(executor.getAgentId(), -1);
                    log.info("进程内任务需要更多信息: taskId={}, agent={}", task.getTaskId(), executor.getAgentId());
                    return;
                }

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
                // Check NEEDS_INFO status from sub-agent
                String resultStatus = (String) body.getOrDefault("status", "SUCCESS");
                if ("NEEDS_INFO".equals(resultStatus)) {
                    task.setStatus("NEEDS_INFO");
                    List<Map<String, Object>> questions = (List<Map<String, Object>>) body.get("questions");
                    task.setQuestions(questions != null ? questions : Collections.emptyList());
                    if (task.getAssignedAgentId() != null) {
                        agentRegistry.adjustLoad(task.getAssignedAgentId(), -1);
                    }
                    log.info("Remote task needs info: taskId={}, agent={}", task.getTaskId(), task.getAssignedAgentId());
                    return;
                }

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

    private static class LLMPlannResult {
        final List<AgentTask> tasks;
        final String rawResponse;
        final String model;
        final String intentAnalysis;
        final Map<String, String> agentSelectionReasoning;
        LLMPlannResult(List<AgentTask> tasks, String rawResponse, String model,
                        String intentAnalysis, Map<String, String> agentSelectionReasoning) {
            this.tasks = tasks;
            this.rawResponse = rawResponse;
            this.model = model;
            this.intentAnalysis = intentAnalysis;
            this.agentSelectionReasoning = agentSelectionReasoning;
        }
    }

    private LLMPlannResult generateTasksWithLLM(String userIntent, Map<String, Object> context,
                                                  String planId, String sessionId,
                                                  String modelConfigId, String promptConfigId) throws Exception {
        List<AgentRegistration> allAgents = agentRegistry.getAllAgents();
        String capabilityList = allAgents.stream()
                .map(AgentRegistration::getCapability)
                .collect(Collectors.joining(", "));
        String agentDescriptions = allAgents.stream()
                .map(a -> "- " + a.getCapability() + ": " + a.getDescription())
                .collect(Collectors.joining("\n"));

        String defaultSystemPrompt = "你是一个任务规划智能体。根据用户需求，分析意图并选择合适的子智能体编排执行计划。\n\n" +
                "【硬性约束 — 必须遵守】\n" +
                "1. 你只能从以下子智能体列表中选择，禁止编造不存在的智能体\n" +
                "2. 如果用户需求不匹配任何已有智能体，请直接告知用户当前平台无法支持\n" +
                "3. agent 字段必须是智能体的 capability 名称，不能是中文或其他描述\n\n" +
                "可用子智能体:\n" + agentDescriptions + "\n" +
                "允许使用的 capability 值: [" + capabilityList + "]\n\n" +
                "请输出严格的JSON格式（不要输出其他内容）:\n" +
                "{\"intent_analysis\":\"对用户意图的理解和分析\",\"agent_selection\":[{\"agent\":\"capability_name\",\"reason\":\"选择该智能体的理由\"}],\"steps\":[{\"id\":\"step1\",\"agent\":\"capability_name\",\"input\":{},\"depends_on\":[]}]}\n" +
                "字段说明:\n" +
                "- intent_analysis: 分析用户想要达成什么目标\n" +
                "- agent_selection: 列出被选中的智能体及选择理由（只选必要的）\n" +
                "- steps: 执行步骤，agent 填 capability_name，depends_on 是前置步骤 id 列表\n" +
                "注意: agent_selection 中的 agent 必须与 steps 中的 agent 一致";

        String systemPrompt = defaultSystemPrompt;
        if (promptConfigId != null && !promptConfigId.isEmpty()) {
            com.platform.agenthub.model.agent.PromptConfig promptConfig = promptConfigStore.findById(promptConfigId);
            if (promptConfig != null && promptConfig.getSystemPrompt() != null && !promptConfig.getSystemPrompt().isEmpty()) {
                systemPrompt = promptConfig.getSystemPrompt() + "\n\n" +
                        buildAgentConstraints(agentDescriptions, capabilityList) + "\n\n" +
                        "请输出严格的JSON格式（不要输出其他内容）:\n" +
                        "{\"intent_analysis\":\"对用户意图的理解和分析\",\"agent_selection\":[{\"agent\":\"capability_name\",\"reason\":\"选择该智能体的理由\"}],\"steps\":[{\"id\":\"step1\",\"agent\":\"capability_name\",\"input\":{},\"depends_on\":[]}]}\n" +
                        "字段说明:\n" +
                        "- intent_analysis: 分析用户想要达成什么目标\n" +
                        "- agent_selection: 列出被选中的智能体及选择理由（只选必要的）\n" +
                        "- steps: 执行步骤，agent 填 capability_name，depends_on 是前置步骤 id 列表\n" +
                        "注意: agent_selection 中的 agent 必须与 steps 中的 agent 一致";
                log.info("Using custom prompt config: id={}, name={}", promptConfig.getId(), promptConfig.getName());
            }
        }

        String userMessage = "用户需求: " + userIntent;
        if (context != null && !context.isEmpty()) {
            userMessage += "\n上下文数据: " + objectMapper.writeValueAsString(context);
        }

        LLMCallResult callResult = callLLM(systemPrompt, userMessage, modelConfigId);
        return parsePlanFromLLM(callResult.response, planId, sessionId, callResult.model);
    }

    private static class LLMCallResult {
        final String response;
        final String model;
        LLMCallResult(String response, String model) {
            this.response = response;
            this.model = model;
        }
    }

    private LLMCallResult callLLMWithDefault(String systemPrompt, String userMessage) throws Exception {
        String response = callLLMInternal(systemPrompt, userMessage, llmApiUrl, llmApiKey, llmModel, 0.3);
        return new LLMCallResult(response, llmModel);
    }

    private ModelConfig resolveModelConfig(String modelConfigId) {
        if (modelConfigId != null && !modelConfigId.isEmpty()) {
            ModelConfig config = modelConfigStore.findById(modelConfigId);
            if (config != null) return config;
            log.warn("Model config {} not found, falling back to store default", modelConfigId);
        }
        return modelConfigStore.findDefault();
    }

    private LLMCallResult callLLM(String systemPrompt, String userMessage, String modelConfigId) throws Exception {
        ModelConfig config = resolveModelConfig(modelConfigId);
        if (config != null) {
            log.info("Using model config: id={}, provider={}, model={}",
                    config.getId(), config.getProvider(), config.getModelName());
            String response = callLLMInternal(systemPrompt, userMessage,
                    config.getApiUrl(), config.getApiKey(),
                    config.getModelName(), config.getTemperature());
            return new LLMCallResult(response, config.getModelName());
        }
        return callLLMWithDefault(systemPrompt, userMessage);
    }

    private String callLLMInternal(String systemPrompt, String userMessage,
                                    String apiUrl, String apiKey, String model, double temperature) throws Exception {
        Map<String, Object> systemMsg = new LinkedHashMap<>();
        systemMsg.put("role", "system");
        systemMsg.put("content", systemPrompt);

        Map<String, Object> userMsg = new LinkedHashMap<>();
        userMsg.put("role", "user");
        userMsg.put("content", userMessage);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", Arrays.asList(systemMsg, userMsg));
        body.put("temperature", temperature);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", "Bearer " + apiKey);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
        ResponseEntity<Map> response = restTemplate.exchange(apiUrl, HttpMethod.POST, entity, Map.class);

        List<Map<String, Object>> choices = (List<Map<String, Object>>) response.getBody().get("choices");
        Map<String, Object> message = (Map<String, Object>) choices.get(0).get("message");
        return (String) message.get("content");
    }

    private LLMPlannResult parsePlanFromLLM(String raw, String planId, String sessionId, String model) throws Exception {
        String cleaned = raw.trim();
        if (cleaned.startsWith("```json")) cleaned = cleaned.substring(7);
        else if (cleaned.startsWith("```")) cleaned = cleaned.substring(3);
        if (cleaned.endsWith("```")) cleaned = cleaned.substring(0, cleaned.length() - 3);
        cleaned = cleaned.trim();

        Map<String, Object> planJson = objectMapper.readValue(cleaned, new TypeReference<Map<String, Object>>() {});

        String intentAnalysis = (String) planJson.getOrDefault("intent_analysis", "");

        // 收集平台已注册的全部 capability
        Set<String> validCapabilities = agentRegistry.getAllAgents().stream()
                .map(AgentRegistration::getCapability)
                .collect(Collectors.toSet());

        Map<String, String> agentSelectionReasoning = new LinkedHashMap<>();
        List<String> invalidAgents = new ArrayList<>();
        List<Map<String, Object>> selections = (List<Map<String, Object>>) planJson.get("agent_selection");
        if (selections != null) {
            for (Map<String, Object> sel : selections) {
                String agent = (String) sel.get("agent");
                String reason = (String) sel.getOrDefault("reason", "");
                if (agent != null) {
                    agentSelectionReasoning.put(agent, reason);
                    if (!validCapabilities.contains(agent)) {
                        invalidAgents.add(agent);
                    }
                }
            }
        }

        if (!invalidAgents.isEmpty()) {
            throw new RuntimeException("LLM 选择了不存在的智能体: " + String.join(", ", invalidAgents) +
                    "。平台可用的智能体: " + String.join(", ", validCapabilities));
        }

        List<Map<String, Object>> steps = (List<Map<String, Object>>) planJson.get("steps");
        List<AgentTask> tasks = new ArrayList<>();
        for (Map<String, Object> step : steps) {
            String capability = (String) step.get("agent");
            if (capability != null && !validCapabilities.contains(capability)) {
                throw new RuntimeException("LLM 步骤引用了不存在的智能体: " + capability +
                        "。平台可用的智能体: " + String.join(", ", validCapabilities));
            }
            AgentTask task = new AgentTask();
            task.setTaskId((String) step.getOrDefault("id", UUID.randomUUID().toString()));
            task.setPlanId(planId);
            task.setSessionId(sessionId);
            task.setCapability(capability);
            task.setInput((Map<String, Object>) step.getOrDefault("input", new LinkedHashMap<>()));
            task.setDependsOn((List<String>) step.getOrDefault("depends_on", Collections.emptyList()));
            tasks.add(task);
        }

        return new LLMPlannResult(tasks, raw, model, intentAnalysis, agentSelectionReasoning);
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
                        || "BIDDING".equals(t.getStatus()) || "RUNNING".equals(t.getStatus())
                        || "NEEDS_INFO".equals(t.getStatus()));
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
