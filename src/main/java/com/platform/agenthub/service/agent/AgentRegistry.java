package com.platform.agenthub.service.agent;

import com.platform.agenthub.model.agent.AgentBid;
import com.platform.agenthub.model.agent.AgentRegistration;
import com.platform.agenthub.model.agent.AgentTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 子智能体注册中心 — 管理子智能体的注册、发现、规则匹配和竞标调度。
 * <p>
 * 调度流程：
 * 1. 规则匹配：按 capability 筛选活跃子智能体
 * 2. 优先级排序：priority 高的优先
 * 3. 竞标机制：优先级相同时，通过 Contract Net 协议让子智能体竞争
 */
@Service
public class AgentRegistry {

    private static final Logger log = LoggerFactory.getLogger(AgentRegistry.class);

    private final Map<String, AgentRegistration> agents = new ConcurrentHashMap<>();
    private final Map<String, List<AgentBid>> pendingBids = new ConcurrentHashMap<>();

    /**
     * 注册子智能体。
     */
    public void register(AgentRegistration registration) {
        agents.put(registration.getAgentId(), registration);
        log.info("子智能体注册: id={}, name={}, capability={}, priority={}",
                registration.getAgentId(), registration.getName(),
                registration.getCapability(), registration.getPriority());
    }

    /**
     * 查找所有可用子智能体。
     */
    public List<AgentRegistration> getAllAgents() {
        return new ArrayList<>(agents.values());
    }

    public AgentRegistration findRegistration(String agentId) {
        return agents.get(agentId);
    }

    public AgentRegistration deregister(String agentId) {
        AgentRegistration removed = agents.remove(agentId);
        if (removed != null) {
            log.info("Agent deregistered: id={}, capability={}", removed.getAgentId(), removed.getCapability());
        }
        return removed;
    }

    /**
     * 按 capability 查找活跃的子智能体，按优先级降序排序。
     * 只返回审核通过（APPROVED）或内置（BUILTIN）的智能体。
     */
    public List<AgentRegistration> findByCapability(String capability) {
        return agents.values().stream()
                .filter(a -> a.isActive() && a.getCapability().equals(capability))
                .filter(a -> isApprovedOrBuiltin(a))
                .sorted((a, b) -> Integer.compare(b.getPriority(), a.getPriority()))
                .collect(Collectors.toList());
    }

    private boolean isApprovedOrBuiltin(AgentRegistration a) {
        return "BUILTIN".equals(a.getAgentType()) || "APPROVED".equals(a.getReviewStatus());
    }

    public List<AgentRegistration> findPending() {
        return agents.values().stream()
                .filter(a -> "PENDING".equals(a.getReviewStatus()))
                .collect(Collectors.toList());
    }

    public AgentRegistration approve(String agentId, String comment) {
        AgentRegistration agent = agents.get(agentId);
        if (agent == null) return null;
        agent.setReviewStatus("APPROVED");
        agent.setReviewComment(comment);
        agent.setReviewedAt(java.time.Instant.now().toString());
        log.info("Agent approved: id={}", agentId);
        return agent;
    }

    public AgentRegistration reject(String agentId, String comment) {
        AgentRegistration agent = agents.get(agentId);
        if (agent == null) return null;
        agent.setReviewStatus("REJECTED");
        agent.setReviewComment(comment);
        agent.setReviewedAt(java.time.Instant.now().toString());
        log.info("Agent rejected: id={}", agentId);
        return agent;
    }

    /**
     * 选择执行者：规则匹配 → 优先级 → 竞标。
     * <p>
     * 1. 按 capability 筛选
     * 2. 最高优先级的候选者
     * 3. 如果只有一个 → 直接指派
     * 4. 如果多个同优先级 → 触发竞标
     */
    public SelectionResult selectAgent(AgentTask task) {
        List<AgentRegistration> candidates = findByCapability(task.getCapability());

        if (candidates.isEmpty()) {
            log.warn("无可用的子智能体处理 capability={}", task.getCapability());
            return new SelectionResult(null, false, "无可用子智能体");
        }

        // 最高优先级
        int maxPriority = candidates.get(0).getPriority();
        List<AgentRegistration> topCandidates = candidates.stream()
                .filter(a -> a.getPriority() == maxPriority)
                .collect(Collectors.toList());

        if (topCandidates.size() == 1) {
            AgentRegistration winner = topCandidates.get(0);
            log.info("规则直接指派: task={}, agent={}, priority={}",
                    task.getTaskId(), winner.getAgentId(), winner.getPriority());
            return new SelectionResult(winner, false, "规则直接指派");
        }

        // 多个同优先级 → 需要竞标
        log.info("触发竞标: task={}, capability={}, 候选数={}",
                task.getTaskId(), task.getCapability(), topCandidates.size());
        return new SelectionResult(null, true, "需要竞标: " + topCandidates.size() + " 个候选者");
    }

    /**
     * 提交竞标出价。
     */
    public void submitBid(AgentBid bid) {
        pendingBids.computeIfAbsent(bid.getTaskId(), k -> new ArrayList<>()).add(bid);
        log.info("收到竞标: taskId={}, agent={}, confidence={}, estTime={}ms",
                bid.getTaskId(), bid.getAgentId(), bid.getConfidence(), bid.getEstimatedTimeMs());
    }

    /**
     * 评估竞标，选出胜者。
     * 综合评分 = 0.4 * confidence + 0.3 * loadScore + 0.3 * timeScore
     */
    public AgentBid evaluateBids(String taskId) {
        List<AgentBid> bids = pendingBids.remove(taskId);
        if (bids == null || bids.isEmpty()) {
            return null;
        }

        // 计算评分
        double maxTime = bids.stream().mapToLong(AgentBid::getEstimatedTimeMs).max().orElse(1);
        int maxLoad = bids.stream().mapToInt(AgentBid::getCurrentLoad).max().orElse(1);

        for (AgentBid bid : bids) {
            double confidenceScore = bid.getConfidence();
            double loadScore = 1.0 - (maxLoad > 0 ? (double) bid.getCurrentLoad() / maxLoad : 0);
            double timeScore = maxTime > 0 ? 1.0 - (double) bid.getEstimatedTimeMs() / maxTime : 0.5;
            bid.setScore(0.4 * confidenceScore + 0.3 * loadScore + 0.3 * timeScore);
        }

        bids.sort((a, b) -> Double.compare(b.getScore(), a.getScore()));
        AgentBid winner = bids.get(0);

        log.info("竞标结果: taskId={}, winner={}, score={:.3f}, 参与数={}",
                taskId, winner.getAgentId(), winner.getScore(), bids.size());
        for (AgentBid bid : bids) {
            log.info("  竞标详情: agent={}, score={:.3f}, confidence={}, load={}, estTime={}ms",
                    bid.getAgentId(), bid.getScore(), bid.getConfidence(),
                    bid.getCurrentLoad(), bid.getEstimatedTimeMs());
        }

        return winner;
    }

    /**
     * 获取指定任务的竞标状态。
     */
    public List<AgentBid> getBidsForTask(String taskId) {
        return pendingBids.getOrDefault(taskId, Collections.emptyList());
    }

    /**
     * 更新子智能体指标。
     */
    public void updateMetrics(String agentId, long responseTimeMs, boolean success) {
        AgentRegistration agent = agents.get(agentId);
        if (agent != null) {
            agent.setAvgResponseMs(
                    (agent.getAvgResponseMs() + responseTimeMs) / 2);
            if (success) {
                agent.setSuccessRate(Math.min(100, agent.getSuccessRate() + 1));
            } else {
                agent.setSuccessRate(Math.max(0, agent.getSuccessRate() - 5));
            }
        }
    }

    /**
     * 增/减子智能体负载计数。
     */
    public void adjustLoad(String agentId, int delta) {
        AgentRegistration agent = agents.get(agentId);
        if (agent != null) {
            agent.setCurrentLoad(Math.max(0, agent.getCurrentLoad() + delta));
        }
    }

    public List<AgentRegistration> findRemoteAgentsWithCallback() {
        return agents.values().stream()
                .filter(a -> "REMOTE".equals(a.getAgentType()))
                .filter(a -> a.getCallbackUrl() != null && !a.getCallbackUrl().isEmpty())
                .collect(Collectors.toList());
    }

    public static class SelectionResult {
        public final AgentRegistration agent;
        public final boolean needsBidding;
        public final String reason;

        public SelectionResult(AgentRegistration agent, boolean needsBidding, String reason) {
            this.agent = agent;
            this.needsBidding = needsBidding;
            this.reason = reason;
        }
    }
}
