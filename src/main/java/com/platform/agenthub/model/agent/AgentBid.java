package com.platform.agenthub.model.agent;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 子智能体竞标出价 — Contract Net 协议中的 Bid。
 */
public class AgentBid {

    @JsonProperty("bid_id")
    private String bidId;
    @JsonProperty("task_id")
    private String taskId;
    @JsonProperty("agent_id")
    private String agentId;
    @JsonProperty("agent_name")
    private String agentName;
    @JsonProperty("estimated_time_ms")
    private long estimatedTimeMs;
    @JsonProperty("confidence")
    private double confidence; // 0.0-1.0
    @JsonProperty("current_load")
    private int currentLoad;
    @JsonProperty("score")
    private double score; // 综合评分

    public AgentBid() {}

    public String getBidId() { return bidId; }
    public void setBidId(String bidId) { this.bidId = bidId; }
    public String getTaskId() { return taskId; }
    public void setTaskId(String taskId) { this.taskId = taskId; }
    public String getAgentId() { return agentId; }
    public void setAgentId(String agentId) { this.agentId = agentId; }
    public String getAgentName() { return agentName; }
    public void setAgentName(String agentName) { this.agentName = agentName; }
    public long getEstimatedTimeMs() { return estimatedTimeMs; }
    public void setEstimatedTimeMs(long estimatedTimeMs) { this.estimatedTimeMs = estimatedTimeMs; }
    public double getConfidence() { return confidence; }
    public void setConfidence(double confidence) { this.confidence = confidence; }
    public int getCurrentLoad() { return currentLoad; }
    public void setCurrentLoad(int currentLoad) { this.currentLoad = currentLoad; }
    public double getScore() { return score; }
    public void setScore(double score) { this.score = score; }
}
