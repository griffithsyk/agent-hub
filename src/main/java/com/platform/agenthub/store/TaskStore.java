package com.platform.agenthub.store;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.agent.AgentPlan;
import com.platform.agenthub.model.agent.AgentTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class TaskStore {

    private static final Logger log = LoggerFactory.getLogger(TaskStore.class);

    private final Map<String, AgentPlan> plans = new ConcurrentHashMap<>();
    private final Map<String, AgentTask> tasks = new ConcurrentHashMap<>();
    private final List<SseEmitter> emitters = Collections.synchronizedList(new ArrayList<SseEmitter>());
    private final ObjectMapper objectMapper;
    private final File storageFile;

    public TaskStore(ObjectMapper objectMapper, String storagePath) {
        this.objectMapper = objectMapper;
        this.storageFile = new File(storagePath);
    }

    public synchronized void load() {
        if (!storageFile.exists()) {
            log.info("No task store file found at {}, starting empty", storageFile.getAbsolutePath());
            return;
        }
        try {
            List<AgentPlan> loaded = objectMapper.readValue(
                    storageFile, new TypeReference<List<AgentPlan>>() {});
            for (AgentPlan plan : loaded) {
                plans.put(plan.getPlanId(), plan);
                for (AgentTask task : plan.getTasks()) {
                    tasks.put(task.getTaskId(), task);
                }
            }
            log.info("Loaded {} plans from {}", loaded.size(), storageFile.getAbsolutePath());
        } catch (Exception e) {
            log.error("Failed to load plans from {}", storageFile.getAbsolutePath(), e);
        }
    }

    public synchronized void savePlan(AgentPlan plan) {
        plans.put(plan.getPlanId(), plan);
        for (AgentTask task : plan.getTasks()) {
            tasks.put(task.getTaskId(), task);
        }
        persist();
    }

    public AgentPlan getPlan(String planId) {
        return plans.get(planId);
    }

    public synchronized void saveTask(AgentTask task) {
        tasks.put(task.getTaskId(), task);
        AgentPlan plan = plans.get(task.getPlanId());
        if (plan != null) {
            List<AgentTask> planTasks = plan.getTasks();
            for (int i = 0; i < planTasks.size(); i++) {
                if (planTasks.get(i).getTaskId().equals(task.getTaskId())) {
                    planTasks.set(i, task);
                    break;
                }
            }
        }
        persist();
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
        List<SseEmitter> snapshot = new ArrayList<>(emitters);
        List<SseEmitter> dead = new ArrayList<>();
        for (SseEmitter emitter : snapshot) {
            try {
                String json = objectMapper.writeValueAsString(data);
                emitter.send(SseEmitter.event().name(eventName).data(json));
            } catch (Exception e) {
                dead.add(emitter);
            }
        }
        emitters.removeAll(dead);
    }

    private void persist() {
        try {
            File parent = storageFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            List<AgentPlan> sorted = new ArrayList<>(plans.values());
            sorted.sort((a, b) -> {
                if (a.getCreatedAt() == null || b.getCreatedAt() == null) return 0;
                return a.getCreatedAt().compareTo(b.getCreatedAt());
            });
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(storageFile, sorted);
        } catch (Exception e) {
            log.error("Failed to persist plans to {}", storageFile.getAbsolutePath(), e);
        }
    }
}
