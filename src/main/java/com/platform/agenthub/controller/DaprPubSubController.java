package com.platform.agenthub.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.dto.AclEnvelope;
import com.platform.agenthub.model.dto.CloudEvent;
import com.platform.agenthub.model.dto.VerificationRecord;
import com.platform.agenthub.model.trade.BillOfLading;
import com.platform.agenthub.model.trade.CommercialInvoice;
import com.platform.agenthub.model.trade.VerificationReport;
import com.platform.agenthub.service.CrossValidatorService;
import com.platform.agenthub.service.DaprPublisherService;
import com.platform.agenthub.service.VlmExtractorService;
import com.platform.agenthub.service.agent.SubAgentDispatcher;
import com.platform.agenthub.store.VerificationStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@RestController
public class DaprPubSubController {

    private static final Logger log = LoggerFactory.getLogger(DaprPubSubController.class);

    private final VlmExtractorService vlmExtractorService;
    private final CrossValidatorService crossValidatorService;
    private final DaprPublisherService daprPublisherService;
    private final VerificationStore verificationStore;
    private final SubAgentDispatcher subAgentDispatcher;
    private final ObjectMapper objectMapper;

    @Value("${dapr.pubsub.topic.result:trade.document.verification.result}")
    private String resultTopic;

    public DaprPubSubController(VlmExtractorService vlmExtractorService,
                                CrossValidatorService crossValidatorService,
                                DaprPublisherService daprPublisherService,
                                VerificationStore verificationStore,
                                SubAgentDispatcher subAgentDispatcher,
                                ObjectMapper objectMapper) {
        this.vlmExtractorService = vlmExtractorService;
        this.crossValidatorService = crossValidatorService;
        this.daprPublisherService = daprPublisherService;
        this.verificationStore = verificationStore;
        this.subAgentDispatcher = subAgentDispatcher;
        this.objectMapper = objectMapper;
    }

    /**
     * Dapr 侧车 GET 此路径获取订阅配置。
     */
    @GetMapping("/dapr/subscribe")
    public String getSubscriptions() {
        return "["
                + "{\"pubsubname\":\"pubsub\",\"topic\":\"trade.document.extract_and_verify\","
                +   "\"route\":\"/dapr/subscribe\"},"
                + "{\"pubsubname\":\"pubsub\",\"topic\":\"agent.task.dispatch\","
                +   "\"route\":\"/dapr/agent/dispatch\"},"
                + "{\"pubsubname\":\"pubsub\",\"topic\":\"agent.task.result\","
                +   "\"route\":\"/dapr/agent/result\"}"
                + "]";
    }

    /**
     * Dapr 投递消息入口 — 支持 CloudEvent 包裹和直接 JSON 两种格式。
     */
    @PostMapping("/dapr/subscribe")
    public void handleExtractAndVerify(@RequestBody byte[] body) {
        AclEnvelope envelope;
        try {
            // 先尝试解析为 CloudEvent（Dapr pub/sub 标准投递格式）
            CloudEvent cloudEvent = objectMapper.readValue(body, CloudEvent.class);
            if (cloudEvent.getData() != null) {
                log.info("收到 CloudEvent 消息 cloudEventId={}, topic={}",
                        cloudEvent.getId(), cloudEvent.getTopic());
                envelope = objectMapper.convertValue(cloudEvent.getData(), AclEnvelope.class);
            } else {
                // fallback: 直接 JSON
                envelope = objectMapper.readValue(body, AclEnvelope.class);
            }
            log.info("解析 AclEnvelope envelopeId={}, sessionId={}, performative={}",
                    envelope.getEnvelopeId(), envelope.getSessionId(), envelope.getPerformative());
        } catch (Exception e) {
            log.error("反序列化消息失败", e);
            return;
        }

        long startTime = System.currentTimeMillis();
        try {
            Map<String, Object> payload = envelope.getPayload();
            String invoiceImageUrl = extractString(payload, "invoice_image_url");
            String blImageUrl = extractString(payload, "bl_image_url");
            String sessionId = envelope.getSessionId();

            log.info("开始 VLM 提取 sessionId={}, invoiceUrl={}, blUrl={}",
                    sessionId, invoiceImageUrl, blImageUrl);

            CommercialInvoice invoice = vlmExtractorService.extractInvoice(invoiceImageUrl);
            BillOfLading bl = vlmExtractorService.extractBillOfLading(blImageUrl);

            log.info("VLM 提取完成 invoiceNo={}, blNo={}", invoice.getInvoiceNo(), bl.getBlNo());

            VerificationReport report = crossValidatorService.verify(sessionId, invoice, bl);
            long elapsed = System.currentTimeMillis() - startTime;

            log.info("交叉核验完成 passed={}, mismatchCount={}",
                    report.isPassed(), report.getMismatchCount());

            verificationStore.record(new VerificationRecord(
                    sessionId, report.getInvoiceNo(), report.getBlNo(),
                    report.isPassed(), report.getMismatchCount(), report.getSummary(),
                    report.getMismatches(), elapsed, "SUCCESS"));

            AclEnvelope resultEnvelope = buildResultEnvelope(envelope, report);
            daprPublisherService.publishVerificationResult(resultEnvelope);

        } catch (Exception e) {
            long elapsed = System.currentTimeMillis() - startTime;
            log.error("处理单证核验任务失败 envelopeId={}", envelope.getEnvelopeId(), e);
            verificationStore.record(new VerificationRecord(
                    envelope.getSessionId(), "N/A", "N/A",
                    false, 0, e.getMessage(),
                    java.util.Collections.emptyList(), elapsed, "FAILURE"));
            publishFailure(envelope, e.getMessage());
        }
    }

    private AclEnvelope buildResultEnvelope(AclEnvelope original, VerificationReport report) {
        Map<String, Object> resultPayload = new HashMap<>();
        resultPayload.put("verification_report", report);
        resultPayload.put("original_envelope_id", original.getEnvelopeId());

        return new AclEnvelope(
                UUID.randomUUID().toString(),
                resultTopic,
                original.getSessionId(),
                "INFORM",
                "trade.document.verification",
                resultPayload
        );
    }

    private void publishFailure(AclEnvelope original, String errorMessage) {
        try {
            Map<String, Object> failurePayload = new HashMap<>();
            failurePayload.put("error", errorMessage);
            failurePayload.put("original_envelope_id", original.getEnvelopeId());

            AclEnvelope failureEnvelope = new AclEnvelope(
                    UUID.randomUUID().toString(),
                    resultTopic,
                    original.getSessionId(),
                    "FAILURE",
                    "trade.document.verification",
                    failurePayload
            );
            daprPublisherService.publishVerificationResult(failureEnvelope);
        } catch (Exception publishError) {
            log.error("发布失败消息也失败 sessionId={}", original.getSessionId(), publishError);
        }
    }

    private static String extractString(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        return value != null ? value.toString() : "";
    }

    /**
     * 接收子智能体通过 Dapr 发布的任务执行结果。
     * 路由到 SubAgentDispatcher 完成 pending future。
     */
    @PostMapping("/dapr/agent/result")
    public void handleTaskResult(@RequestBody byte[] body) {
        AclEnvelope envelope;
        try {
            CloudEvent cloudEvent = objectMapper.readValue(body, CloudEvent.class);
            if (cloudEvent.getData() != null) {
                envelope = objectMapper.convertValue(cloudEvent.getData(), AclEnvelope.class);
            } else {
                envelope = objectMapper.readValue(body, AclEnvelope.class);
            }
        } catch (Exception e) {
            log.error("反序列化任务结果消息失败", e);
            return;
        }

        Map<String, Object> payload = envelope.getPayload();
        String taskId = (String) payload.get("task_id");
        log.info("收到任务结果: taskId={}, status={}", taskId, payload.get("status"));

        subAgentDispatcher.completeTask(taskId, payload);
    }
}
