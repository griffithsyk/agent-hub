package com.platform.agenthub.service.agent;

import com.platform.agenthub.model.agent.AgentTask;
import com.platform.agenthub.model.dto.AclEnvelope;
import com.platform.agenthub.service.DaprPublisherService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 子智能体任务派发器 — 通过 Dapr pub/sub 派发任务并等待结果。
 * <p>
 * 派发流程:
 * 1. 注册 CompletableFuture（先注册再发布，防竞态）
 * 2. 构建 AclEnvelope 发布到 agent.task.dispatch
 * 3. SubAgentController 执行后发布结果到 agent.task.result
 * 4. DaprPubSubController 接收结果后调用 completeTask() 解除阻塞
 */
@Service
public class SubAgentDispatcher {

    private static final Logger log = LoggerFactory.getLogger(SubAgentDispatcher.class);

    private final DaprPublisherService daprPublisherService;

    private final ConcurrentHashMap<String, CompletableFuture<Map<String, Object>>> pendingResults
            = new ConcurrentHashMap<>();

    public SubAgentDispatcher(DaprPublisherService daprPublisherService) {
        this.daprPublisherService = daprPublisherService;
    }

    /**
     * 派发任务到 Dapr，返回 Future 在结果到达时完成。
     */
    public CompletableFuture<Map<String, Object>> dispatch(AgentTask task) {
        CompletableFuture<Map<String, Object>> future = new CompletableFuture<>();

        // 先注册，再发布 — 防止结果先到达
        pendingResults.put(task.getTaskId(), future);

        try {
            AclEnvelope envelope = buildDispatchEnvelope(task);
            daprPublisherService.publishTaskDispatch(envelope);
            log.info("任务已派发: taskId={}, capability={}, agent={}",
                    task.getTaskId(), task.getCapability(), task.getAssignedAgentId());
        } catch (Exception e) {
            // 发布失败，移除 future 并立即以异常完成
            pendingResults.remove(task.getTaskId());
            Map<String, Object> errorResult = new LinkedHashMap<>();
            errorResult.put("error", "Dapr 发布失败: " + e.getMessage());
            future.complete(errorResult);
            log.error("任务派发失败: taskId={}", task.getTaskId(), e);
        }

        return future;
    }

    /**
     * 结果回调 — 由 DaprPubSubController 在收到 agent.task.result 时调用。
     * 返回 true 表示成功匹配并完成了一个 pending future。
     */
    public boolean completeTask(String taskId, Map<String, Object> result) {
        CompletableFuture<Map<String, Object>> future = pendingResults.remove(taskId);
        if (future != null) {
            future.complete(result);
            log.info("任务结果已回调: taskId={}, status={}", taskId, result.get("status"));
            return true;
        }
        log.warn("收到未知任务的结果: taskId={}", taskId);
        return false;
    }

    /**
     * 获取当前等待中的任务数。
     */
    public int getPendingCount() {
        return pendingResults.size();
    }

    private AclEnvelope buildDispatchEnvelope(AgentTask task) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("task_id", task.getTaskId());
        payload.put("plan_id", task.getPlanId());
        payload.put("session_id", task.getSessionId());
        payload.put("capability", task.getCapability());
        payload.put("assigned_agent_id", task.getAssignedAgentId());
        payload.put("input", task.getInput() != null ? task.getInput() : new LinkedHashMap<>());

        return new AclEnvelope(
                UUID.randomUUID().toString(),
                "agent.task.dispatch",
                task.getSessionId(),
                "REQUEST",
                "agent.task.execute",
                payload
        );
    }
}
