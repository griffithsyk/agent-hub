package com.platform.agenthub.model.agent;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

public class AgentTask {

    @JsonProperty("task_id")
    private String taskId;
    @JsonProperty("session_id")
    private String sessionId;
    @JsonProperty("plan_id")
    private String planId;
    @JsonProperty("agent_name")
    private String agentName;
    @JsonProperty("capability")
    private String capability;
    @JsonProperty("status")
    private String status; // PENDING, BIDDING, DISPATCHED, RUNNING, SUCCESS, FAILED, NEEDS_INFO
    @JsonProperty("input")
    private Map<String, Object> input;
    @JsonProperty("output")
    private Map<String, Object> output;
    @JsonProperty("depends_on")
    private List<String> dependsOn;
    @JsonProperty("created_at")
    private String createdAt;
    @JsonProperty("completed_at")
    private String completedAt;
    @JsonProperty("error_msg")
    private String errorMsg;
    @JsonProperty("assigned_agent_id")
    private String assignedAgentId;
    @JsonProperty("bid_winner")
    private AgentBid bidWinner;
    @JsonProperty("questions")
    private List<Map<String, Object>> questions;
    @JsonProperty("retry_count")
    private int retryCount;
    @JsonProperty("max_retries")
    private int maxRetries = 3;

    public AgentTask() {
        this.status = "PENDING";
        this.createdAt = java.time.Instant.now().toString();
    }

    // Getters and setters
    public String getTaskId() { return taskId; }
    public void setTaskId(String taskId) { this.taskId = taskId; }
    public String getSessionId() { return sessionId; }
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }
    public String getPlanId() { return planId; }
    public void setPlanId(String planId) { this.planId = planId; }
    public String getAgentName() { return agentName; }
    public void setAgentName(String agentName) { this.agentName = agentName; }
    public String getCapability() { return capability; }
    public void setCapability(String capability) { this.capability = capability; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Map<String, Object> getInput() { return input; }
    public void setInput(Map<String, Object> input) { this.input = input; }
    public Map<String, Object> getOutput() { return output; }
    public void setOutput(Map<String, Object> output) { this.output = output; }
    public java.util.List<String> getDependsOn() { return dependsOn; }
    public void setDependsOn(java.util.List<String> dependsOn) { this.dependsOn = dependsOn; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public String getCompletedAt() { return completedAt; }
    public void setCompletedAt(String completedAt) { this.completedAt = completedAt; }
    public String getErrorMsg() { return errorMsg; }
    public void setErrorMsg(String errorMsg) { this.errorMsg = errorMsg; }
    public String getAssignedAgentId() { return assignedAgentId; }
    public void setAssignedAgentId(String assignedAgentId) { this.assignedAgentId = assignedAgentId; }
    public AgentBid getBidWinner() { return bidWinner; }
    public void setBidWinner(AgentBid bidWinner) { this.bidWinner = bidWinner; }
    public List<Map<String, Object>> getQuestions() { return questions; }
    public void setQuestions(List<Map<String, Object>> questions) { this.questions = questions; }
    public int getRetryCount() { return retryCount; }
    public void setRetryCount(int retryCount) { this.retryCount = retryCount; }
    public int getMaxRetries() { return maxRetries; }
    public void setMaxRetries(int maxRetries) { this.maxRetries = maxRetries; }
}
