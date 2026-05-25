package com.platform.agenthub.service.agent;

import com.platform.agenthub.model.agent.AgentBid;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 子智能体统一接口 — 渐进式披露能力声明。
 * <p>
 * Level 1 (必需):  getAgentId / getName / getCapability / getDescription / getPriority / execute
 * Level 2 (可选):  getOutputKey()              — 输出字段名，用于依赖注入
 * Level 3 (可选):  getRequiredCapabilities()   — 前置能力依赖，平台据此构建拓扑
 * Level 4 (可选):  getContextKeys()            — 从用户 context 消费的字段
 */
public interface SubAgent {

    String getAgentId();

    String getName();

    String getCapability();

    String getDescription();

    int getPriority();

    Map<String, Object> execute(Map<String, Object> input);

    /**
     * 输出字段名 — 后续任务通过此 key 获取本智能体的输出。
     * 默认返回 capability 名。
     */
    default String getOutputKey() {
        return getCapability();
    }

    /**
     * 声明前置能力依赖 — 平台据此自动构建执行拓扑。
     * 默认无依赖（可立即执行）。
     */
    default List<String> getRequiredCapabilities() {
        return Collections.emptyList();
    }

    /**
     * 从用户提交的 context 中消费哪些字段作为初始输入。
     * 默认不消费任何 context 字段。
     */
    default List<String> getContextKeys() {
        return Collections.emptyList();
    }

    /**
     * 提交竞标出价 — 返回对该任务的评估。
     */
    default AgentBid estimateBid(String taskId, Map<String, Object> input) {
        AgentBid bid = new AgentBid();
        bid.setBidId(java.util.UUID.randomUUID().toString());
        bid.setTaskId(taskId);
        bid.setAgentId(getAgentId());
        bid.setAgentName(getName());
        bid.setConfidence(0.8);
        bid.setEstimatedTimeMs(100);
        bid.setCurrentLoad(0);
        return bid;
    }
}
