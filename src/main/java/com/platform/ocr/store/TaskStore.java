package com.platform.ocr.store;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.ocr.model.agent.AgentPlan;
import com.platform.ocr.model.agent.AgentTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 任务和计划状态存储。
 */
public class TaskStore {

    private static final Logger log = LoggerFactory.getLogger(TaskStore.class);

    private final Map<String, AgentPlan> plans = new ConcurrentHashMap<>();
    private final Map<String, AgentTask> tasks = new ConcurrentHashMap<>();
    private final List<SseEmitter> emitters = Collections.synchronizedList(new ArrayList<SseEmitter>());
    private final ObjectMapper objectMapper;

    public TaskStore(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void savePlan(AgentPlan plan) {
        plans.put(plan.getPlanId(), plan);
        for (AgentTask task : plan.getTasks()) {
            tasks.put(task.getTaskId(), task);
        }
    }

    public AgentPlan getPlan(String planId) {
        return plans.get(planId);
    }

    public void saveTask(AgentTask task) {
        tasks.put(task.getTaskId(), task);
    }

    public AgentTask getTask(String taskId) {
        return tasks.get(taskId);
    }

    public List<AgentPlan> getAllPlans() {
        List<AgentPlan> sorted = new ArrayList<>(plans.values());
        sorted.sort((a, b) -> {
            if (a.getCreatedAt() == null || b.getCreatedAt() == null) return 0;
            return b.getCreatedAt().compareTo(a.getCreatedAt());
        });
        return sorted;
    }

    public List<AgentTask> getTasksByPlan(String planId) {
        AgentPlan plan = plans.get(planId);
        return plan != null ? plan.getTasks() : Collections.emptyList();
    }

    public SseEmitter createEmitter() {
        SseEmitter emitter = new SseEmitter(300_000L);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(e -> emitters.remove(emitter));
        return emitter;
    }

    public void pushSse(String eventName, Object data) {
        List<SseEmitter> dead = new ArrayList<>();
        for (SseEmitter emitter : emitters) {
            try {
                String json = objectMapper.writeValueAsString(data);
                emitter.send(SseEmitter.event().name(eventName).data(json));
            } catch (Exception e) {
                dead.add(emitter);
            }
        }
        emitters.removeAll(dead);
    }
}
