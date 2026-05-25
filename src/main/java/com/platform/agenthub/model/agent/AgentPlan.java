package com.platform.agenthub.model.agent;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class AgentPlan {

    @JsonProperty("plan_id")
    private String planId;
    @JsonProperty("session_id")
    private String sessionId;
    @JsonProperty("user_intent")
    private String userIntent;
    @JsonProperty("status")
    private String status; // CREATED, EXECUTING, COMPLETED, FAILED
    @JsonProperty("tasks")
    private List<AgentTask> tasks;
    @JsonProperty("created_at")
    private String createdAt;
    @JsonProperty("completed_at")
    private String completedAt;
    @JsonProperty("result")
    private Map<String, Object> result;
    @JsonProperty("model_config_id")
    private String modelConfigId;
    @JsonProperty("user_account_id")
    private String userAccountId;
    @JsonProperty("llm_raw_response")
    private String llmRawResponse;
    @JsonProperty("llm_model")
    private String llmModel;
    @JsonProperty("intent_analysis")
    private String intentAnalysis;
    @JsonProperty("agent_selection_reasoning")
    private Map<String, String> agentSelectionReasoning;
    @JsonProperty("error_msg")
    private String errorMsg;
    @JsonProperty("prompt_config_id")
    private String promptConfigId;
    @JsonProperty("messages")
    private List<Map<String, String>> messages;
    @JsonProperty("llm_processing")
    private boolean llmProcessing;
    @JsonProperty("collected_context")
    private Map<String, Object> collectedContext;
    @JsonProperty("uploaded_files")
    private List<Map<String, Object>> uploadedFiles;
    @JsonProperty("awaiting_task_id")
    private String awaitingTaskId;

    public AgentPlan() {
        this.status = "CREATED";
        this.tasks = new ArrayList<>();
        this.result = new LinkedHashMap<>();
        this.messages = new ArrayList<>();
        this.uploadedFiles = new ArrayList<>();
        this.createdAt = java.time.Instant.now().toString();
    }

    public String getPlanId() { return planId; }
    public void setPlanId(String planId) { this.planId = planId; }
    public String getSessionId() { return sessionId; }
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }
    public String getUserIntent() { return userIntent; }
    public void setUserIntent(String userIntent) { this.userIntent = userIntent; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public List<AgentTask> getTasks() { return tasks; }
    public void setTasks(List<AgentTask> tasks) { this.tasks = tasks; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public String getCompletedAt() { return completedAt; }
    public void setCompletedAt(String completedAt) { this.completedAt = completedAt; }
    public Map<String, Object> getResult() { return result; }
    public void setResult(Map<String, Object> result) { this.result = result; }
    public String getModelConfigId() { return modelConfigId; }
    public void setModelConfigId(String modelConfigId) { this.modelConfigId = modelConfigId; }
    public String getUserAccountId() { return userAccountId; }
    public void setUserAccountId(String userAccountId) { this.userAccountId = userAccountId; }
    public String getLlmRawResponse() { return llmRawResponse; }
    public void setLlmRawResponse(String llmRawResponse) { this.llmRawResponse = llmRawResponse; }
    public String getLlmModel() { return llmModel; }
    public void setLlmModel(String llmModel) { this.llmModel = llmModel; }
    public String getIntentAnalysis() { return intentAnalysis; }
    public void setIntentAnalysis(String intentAnalysis) { this.intentAnalysis = intentAnalysis; }
    public Map<String, String> getAgentSelectionReasoning() { return agentSelectionReasoning; }
    public void setAgentSelectionReasoning(Map<String, String> agentSelectionReasoning) { this.agentSelectionReasoning = agentSelectionReasoning; }
    public String getErrorMsg() { return errorMsg; }
    public void setErrorMsg(String errorMsg) { this.errorMsg = errorMsg; }
    public String getPromptConfigId() { return promptConfigId; }
    public void setPromptConfigId(String promptConfigId) { this.promptConfigId = promptConfigId; }
    public List<Map<String, String>> getMessages() { return messages; }
    public void setMessages(List<Map<String, String>> messages) { this.messages = messages; }
    public boolean isLlmProcessing() { return llmProcessing; }
    public void setLlmProcessing(boolean llmProcessing) { this.llmProcessing = llmProcessing; }
    public Map<String, Object> getCollectedContext() { return collectedContext; }
    public void setCollectedContext(Map<String, Object> collectedContext) { this.collectedContext = collectedContext; }
    public List<Map<String, Object>> getUploadedFiles() { return uploadedFiles; }
    public void setUploadedFiles(List<Map<String, Object>> uploadedFiles) { this.uploadedFiles = uploadedFiles; }
    public void addUploadedFile(Map<String, Object> fileInfo) { this.uploadedFiles.add(fileInfo); }
    public String getAwaitingTaskId() { return awaitingTaskId; }
    public void setAwaitingTaskId(String awaitingTaskId) { this.awaitingTaskId = awaitingTaskId; }
    public void addMessage(String role, String content) {
        Map<String, String> msg = new LinkedHashMap<>();
        msg.put("role", role);
        msg.put("content", content);
        msg.put("timestamp", java.time.Instant.now().toString());
        messages.add(msg);
    }
}
