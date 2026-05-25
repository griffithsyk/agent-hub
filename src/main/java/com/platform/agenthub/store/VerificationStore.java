package com.platform.agenthub.store;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.dto.VerificationRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 内存存储 — 保存最近 200 条核验记录，支持 SSE 实时推送。
 */
public class VerificationStore {

    private static final Logger log = LoggerFactory.getLogger(VerificationStore.class);
    private static final int MAX_RECORDS = 200;

    private final Deque<VerificationRecord> records = new ConcurrentLinkedDeque<>();
    private final AtomicInteger totalCount = new AtomicInteger(0);
    private final AtomicInteger passedCount = new AtomicInteger(0);
    private final AtomicInteger failedCount = new AtomicInteger(0);
    private final List<SseEmitter> emitters = Collections.synchronizedList(new ArrayList<SseEmitter>());
    private final ObjectMapper objectMapper;

    public VerificationStore(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void record(VerificationRecord vr) {
        records.addFirst(vr);
        while (records.size() > MAX_RECORDS) {
            records.removeLast();
        }
        totalCount.incrementAndGet();
        if (vr.isPassed()) {
            passedCount.incrementAndGet();
        } else {
            failedCount.incrementAndGet();
        }
        pushSse("verification_result", vr);
        log.info("记录核验结果 sessionId={}, passed={}, total={}", vr.getSessionId(), vr.isPassed(), totalCount.get());
    }

    public Map<String, Object> getStats() {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", totalCount.get());
        stats.put("passed", passedCount.get());
        stats.put("failed", failedCount.get());
        double avgTime = 0;
        if (!records.isEmpty()) {
            long totalTime = 0;
            int count = 0;
            for (VerificationRecord r : records) {
                totalTime += r.getProcessingTimeMs();
                count++;
            }
            avgTime = (double) totalTime / count;
        }
        stats.put("avgProcessingTimeMs", Math.round(avgTime * 100.0) / 100.0);
        return stats;
    }

    public List<VerificationRecord> getResults(int page, int size) {
        List<VerificationRecord> all = new ArrayList<>(records);
        int from = page * size;
        if (from >= all.size()) {
            return Collections.emptyList();
        }
        int to = Math.min(from + size, all.size());
        return all.subList(from, to);
    }

    public Optional<VerificationRecord> getBySessionId(String sessionId) {
        for (VerificationRecord r : records) {
            if (sessionId.equals(r.getSessionId())) {
                return Optional.of(r);
            }
        }
        return Optional.empty();
    }

    public SseEmitter createEmitter() {
        SseEmitter emitter = new SseEmitter(300_000L);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(e -> emitters.remove(emitter));
        return emitter;
    }

    private void pushSse(String eventName, Object data) {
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
