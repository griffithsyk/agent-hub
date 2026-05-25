package com.platform.agenthub.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.dto.AclEnvelope;
import com.platform.agenthub.model.dto.VerificationRecord;
import com.platform.agenthub.model.trade.BillOfLading;
import com.platform.agenthub.model.trade.CommercialInvoice;
import com.platform.agenthub.model.trade.VerificationReport;
import com.platform.agenthub.service.CrossValidatorService;
import com.platform.agenthub.service.VlmExtractorService;
import com.platform.agenthub.store.TaskStore;
import com.platform.agenthub.store.VerificationStore;
import com.platform.agenthub.model.agent.AgentPlan;
import com.platform.agenthub.model.agent.AgentTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.*;

@RestController
@RequestMapping("/api")
public class DashboardController {

    private static final Logger log = LoggerFactory.getLogger(DashboardController.class);

    private final VerificationStore store;
    private final TaskStore taskStore;
    private final VlmExtractorService vlmExtractorService;
    private final CrossValidatorService crossValidatorService;
    private final ObjectMapper objectMapper;

    @Value("${dapr.http.port:3501}")
    private int daprHttpPort;

    @Value("${dapr.http.host:localhost}")
    private String daprHttpHost;

    public DashboardController(VerificationStore store,
                               TaskStore taskStore,
                               VlmExtractorService vlmExtractorService,
                               CrossValidatorService crossValidatorService,
                               ObjectMapper objectMapper) {
        this.store = store;
        this.taskStore = taskStore;
        this.vlmExtractorService = vlmExtractorService;
        this.crossValidatorService = crossValidatorService;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> stats() {
        List<AgentPlan> allPlans = taskStore.getAllPlans();
        int totalPlans = allPlans.size();
        int completedPlans = 0;
        int failedPlans = 0;
        int totalTasks = 0;
        int successTasks = 0;
        int failedTasks = 0;
        for (AgentPlan plan : allPlans) {
            if ("COMPLETED".equals(plan.getStatus())) completedPlans++;
            else if ("FAILED".equals(plan.getStatus())) failedPlans++;
            for (AgentTask task : plan.getTasks()) {
                totalTasks++;
                if ("SUCCESS".equals(task.getStatus())) successTasks++;
                else if ("FAILED".equals(task.getStatus())) failedTasks++;
            }
        }
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total_plans", totalPlans);
        stats.put("completed_plans", completedPlans);
        stats.put("failed_plans", failedPlans);
        stats.put("total_tasks", totalTasks);
        stats.put("success_tasks", successTasks);
        stats.put("failed_tasks", failedTasks);
        stats.put("total", ((Number) store.getStats().get("total")).intValue());
        stats.put("passed", ((Number) store.getStats().get("passed")).intValue());
        stats.put("avgProcessingTimeMs", store.getStats().get("avgProcessingTimeMs"));
        return ResponseEntity.ok(stats);
    }

    @GetMapping("/results")
    public ResponseEntity<Map<String, Object>> results(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        List<VerificationRecord> data = store.getResults(page, size);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("data", data);
        response.put("page", page);
        response.put("size", size);
        response.put("total", ((Number) store.getStats().get("total")).intValue());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/results/{sessionId}")
    public ResponseEntity<?> resultBySession(@PathVariable String sessionId) {
        Optional<VerificationRecord> found = store.getBySessionId(sessionId);
        if (found.isPresent()) {
            return ResponseEntity.ok(found.get());
        }
        Map<String, String> error = new LinkedHashMap<>();
        error.put("error", "Not found");
        error.put("session_id", sessionId);
        return ResponseEntity.status(404).body(error);
    }

    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events() {
        return store.createEmitter();
    }

    @PostMapping("/trigger")
    public ResponseEntity<Map<String, Object>> trigger(@RequestBody Map<String, String> body) {
        String invoiceUrl = body.getOrDefault("invoice_image_url", "");
        String blUrl = body.getOrDefault("bl_image_url", "");
        String sessionId = body.getOrDefault("session_id", "manual-" + UUID.randomUUID().toString().substring(0, 8));

        if (invoiceUrl.isEmpty() || blUrl.isEmpty()) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("error", "invoice_image_url and bl_image_url are required");
            return ResponseEntity.badRequest().body(error);
        }

        long start = System.currentTimeMillis();
        try {
            CommercialInvoice invoice = vlmExtractorService.extractInvoice(invoiceUrl);
            BillOfLading bl = vlmExtractorService.extractBillOfLading(blUrl);
            VerificationReport report = crossValidatorService.verify(sessionId, invoice, bl);
            long elapsed = System.currentTimeMillis() - start;

            VerificationRecord record = new VerificationRecord(
                    sessionId, report.getInvoiceNo(), report.getBlNo(),
                    report.isPassed(), report.getMismatchCount(), report.getSummary(),
                    report.getMismatches(), elapsed, "SUCCESS");
            store.record(record);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", "SUCCESS");
            result.put("session_id", sessionId);
            result.put("passed", report.isPassed());
            result.put("mismatch_count", report.getMismatchCount());
            result.put("processing_time_ms", elapsed);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            long elapsed = System.currentTimeMillis() - start;
            VerificationRecord record = new VerificationRecord(
                    sessionId, "N/A", "N/A",
                    false, 0, e.getMessage(),
                    Collections.emptyList(), elapsed, "FAILURE");
            store.record(record);

            Map<String, Object> error = new LinkedHashMap<>();
            error.put("status", "FAILURE");
            error.put("session_id", sessionId);
            error.put("error", e.getMessage());
            error.put("processing_time_ms", elapsed);
            return ResponseEntity.ok(error);
        }
    }

    @GetMapping("/dapr-status")
    public ResponseEntity<Map<String, Object>> daprStatus() {
        Map<String, Object> status = new LinkedHashMap<>();
        try {
            java.net.HttpURLConnection conn = (java.net.HttpURLConnection)
                    new java.net.URL("http://" + daprHttpHost + ":" + daprHttpPort + "/v1.0/healthz").openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(3000);
            int code = conn.getResponseCode();
            status.put("sidecar_healthy", code == 204);
            status.put("sidecar_port", daprHttpPort);
        } catch (Exception e) {
            status.put("sidecar_healthy", false);
            status.put("sidecar_port", daprHttpPort);
            status.put("error", e.getMessage());
        }
        status.put("subscriptions", Collections.singletonList(
                Collections.singletonMap("topic", "trade.document.extract_and_verify")));
        return ResponseEntity.ok(status);
    }
}
