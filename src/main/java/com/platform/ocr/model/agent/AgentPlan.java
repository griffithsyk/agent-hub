package com.platform.ocr.model.agent;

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

    public AgentPlan() {
        this.status = "CREATED";
        this.tasks = new ArrayList<>();
        this.result = new LinkedHashMap<>();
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
}
