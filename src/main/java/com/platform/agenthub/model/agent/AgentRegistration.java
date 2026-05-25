package com.platform.agenthub.model.agent;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 子智能体注册信息 — 描述子智能体的能力和元数据。
 */
public class AgentRegistration {

    @JsonProperty("agent_id")
    private String agentId;
    @JsonProperty("name")
    private String name;
    @JsonProperty("capability")
    private String capability;
    @JsonProperty("description")
    private String description;
    @JsonProperty("priority")
    private int priority; // 1-10, higher = preferred
    @JsonProperty("version")
    private String version;
    @JsonProperty("active")
    private boolean active;
    @JsonProperty("avg_response_ms")
    private long avgResponseMs;
    @JsonProperty("success_rate")
    private int successRate; // 0-100
    @JsonProperty("current_load")
    private int currentLoad;

    @JsonProperty("output_key")
    private String outputKey;

    @JsonProperty("required_capabilities")
    private List<String> requiredCapabilities;

    @JsonProperty("context_keys")
    private List<String> contextKeys;

    @JsonProperty("callback_url")
    private String callbackUrl;

    @JsonProperty("agent_type")
    private String agentType;

    @JsonProperty("registered_at")
    private String registeredAt;

    @JsonProperty("review_status")
    private String reviewStatus;

    @JsonProperty("review_comment")
    private String reviewComment;

    @JsonProperty("reviewed_at")
    private String reviewedAt;

    @JsonProperty("merchant_name")
    private String merchantName;

    @JsonProperty("status")
    private String status;

    @JsonProperty("last_heartbeat_at")
    private String lastHeartbeatAt;

    @JsonProperty("last_probe_at")
    private String lastProbeAt;

    @JsonProperty("consecutive_failures")
    private int consecutiveFailures;

    public AgentRegistration() {}

    public AgentRegistration(String agentId, String name, String capability,
                             String description, int priority, String version) {
        this.agentId = agentId;
        this.name = name;
        this.capability = capability;
        this.description = description;
        this.priority = priority;
        this.version = version;
        this.active = true;
        this.avgResponseMs = 0;
        this.successRate = 100;
        this.currentLoad = 0;
    }

    public String getAgentId() { return agentId; }
    public void setAgentId(String agentId) { this.agentId = agentId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCapability() { return capability; }
    public void setCapability(String capability) { this.capability = capability; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public int getPriority() { return priority; }
    public void setPriority(int priority) { this.priority = priority; }
    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public long getAvgResponseMs() { return avgResponseMs; }
    public void setAvgResponseMs(long avgResponseMs) { this.avgResponseMs = avgResponseMs; }
    public int getSuccessRate() { return successRate; }
    public void setSuccessRate(int successRate) { this.successRate = successRate; }
    public int getCurrentLoad() { return currentLoad; }
    public void setCurrentLoad(int currentLoad) { this.currentLoad = currentLoad; }
    public String getOutputKey() { return outputKey; }
    public void setOutputKey(String outputKey) { this.outputKey = outputKey; }
    public List<String> getRequiredCapabilities() { return requiredCapabilities; }
    public void setRequiredCapabilities(List<String> requiredCapabilities) { this.requiredCapabilities = requiredCapabilities; }
    public List<String> getContextKeys() { return contextKeys; }
    public void setContextKeys(List<String> contextKeys) { this.contextKeys = contextKeys; }
    public String getCallbackUrl() { return callbackUrl; }
    public void setCallbackUrl(String callbackUrl) { this.callbackUrl = callbackUrl; }
    public String getAgentType() { return agentType; }
    public void setAgentType(String agentType) { this.agentType = agentType; }
    public String getRegisteredAt() { return registeredAt; }
    public void setRegisteredAt(String registeredAt) { this.registeredAt = registeredAt; }
    public String getReviewStatus() { return reviewStatus; }
    public void setReviewStatus(String reviewStatus) { this.reviewStatus = reviewStatus; }
    public String getReviewComment() { return reviewComment; }
    public void setReviewComment(String reviewComment) { this.reviewComment = reviewComment; }
    public String getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(String reviewedAt) { this.reviewedAt = reviewedAt; }
    public String getMerchantName() { return merchantName; }
    public void setMerchantName(String merchantName) { this.merchantName = merchantName; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getLastHeartbeatAt() { return lastHeartbeatAt; }
    public void setLastHeartbeatAt(String lastHeartbeatAt) { this.lastHeartbeatAt = lastHeartbeatAt; }
    public String getLastProbeAt() { return lastProbeAt; }
    public void setLastProbeAt(String lastProbeAt) { this.lastProbeAt = lastProbeAt; }
    public int getConsecutiveFailures() { return consecutiveFailures; }
    public void setConsecutiveFailures(int consecutiveFailures) { this.consecutiveFailures = consecutiveFailures; }
}
