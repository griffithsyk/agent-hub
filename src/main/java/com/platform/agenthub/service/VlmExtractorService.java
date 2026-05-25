package com.platform.agenthub.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.trade.BillOfLading;
import com.platform.agenthub.model.trade.CommercialInvoice;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;

/**
 * 封装多模态大模型调用，从单据图像中提取结构化数据。
 * 使用 RestTemplate 调用 OpenAI 兼容接口。
 */
@Service
public class VlmExtractorService {

    private static final Logger log = LoggerFactory.getLogger(VlmExtractorService.class);

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${vlm.extractor.mock:true}")
    private boolean mockMode;

    @Value("${vlm.extractor.max-retries:3}")
    private int maxRetries;

    @Value("${vlm.extractor.api-url:http://localhost:8000/v1/chat/completions}")
    private String apiUrl;

    @Value("${vlm.extractor.api-key:sk-placeholder}")
    private String apiKey;

    @Value("${vlm.extractor.model:qwen-vl-plus}")
    private String model;

    @Value("${vlm.extractor.temperature:0.1}")
    private double temperature;

    private static final String INVOICE_SYSTEM_PROMPT =
            "你是一名资深国际贸易单证审核员。\n" +
            "请根据提供的商业发票图像，提取以下字段并以严格的 JSON 格式返回，不要输出任何其他内容：\n" +
            "{\n" +
            "  \"seller_name\": \"卖方公司全称\",\n" +
            "  \"buyer_name\": \"买方公司全称\",\n" +
            "  \"invoice_no\": \"发票编号\",\n" +
            "  \"invoice_date\": \"开票日期 (YYYY-MM-DD)\",\n" +
            "  \"total_amount\": 12345.67,\n" +
            "  \"currency\": \"币种代码 (如 USD, CNY, EUR)\",\n" +
            "  \"total_quantity\": 100,\n" +
            "  \"port_of_loading\": \"起运港\",\n" +
            "  \"port_of_discharge\": \"卸货港\",\n" +
            "  \"goods_description\": \"货物描述\"\n" +
            "}\n" +
            "如果某个字段无法识别，请填 null。只输出 JSON，不要输出解释文字。";

    private static final String BL_SYSTEM_PROMPT =
            "你是一名资深国际贸易单证审核员。\n" +
            "请根据提供的提单 (Bill of Lading) 图像，提取以下字段并以严格的 JSON 格式返回，不要输出任何其他内容：\n" +
            "{\n" +
            "  \"bl_no\": \"提单号\",\n" +
            "  \"shipper\": \"发货人公司全称\",\n" +
            "  \"consignee\": \"收货人公司全称\",\n" +
            "  \"notify_party\": \"通知方\",\n" +
            "  \"vessel_name\": \"船名航次\",\n" +
            "  \"port_of_loading\": \"起运港\",\n" +
            "  \"port_of_discharge\": \"卸货港\",\n" +
            "  \"total_quantity\": 100,\n" +
            "  \"goods_description\": \"货物描述\",\n" +
            "  \"gross_weight\": 12345.67,\n" +
            "  \"measurement\": \"体积\"\n" +
            "}\n" +
            "如果某个字段无法识别，请填 null。只输出 JSON，不要输出解释文字。";

    public VlmExtractorService(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    public CommercialInvoice extractInvoice(String imageUrl) {
        if (mockMode) {
            log.info("[MOCK] 返回预设 CommercialInvoice 数据");
            return mockInvoice();
        }
        return callVlmAndParse(imageUrl, INVOICE_SYSTEM_PROMPT, CommercialInvoice.class, "CommercialInvoice");
    }

    public BillOfLading extractBillOfLading(String imageUrl) {
        if (mockMode) {
            log.info("[MOCK] 返回预设 BillOfLading 数据");
            return mockBillOfLading();
        }
        return callVlmAndParse(imageUrl, BL_SYSTEM_PROMPT, BillOfLading.class, "BillOfLading");
    }

    private <T> T callVlmAndParse(String imageUrl, String systemPrompt, Class<T> targetType, String docType) {
        String userMessage = "请提取此单据中的结构化数据。图像地址: " + imageUrl;

        Exception lastException = null;
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                log.debug("VLM 提取 {} 第 {}/{} 次尝试, imageUrl={}", docType, attempt, maxRetries, imageUrl);

                Map<String, Object> requestBody = buildRequestBody(systemPrompt, userMessage);

                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                headers.set("Authorization", "Bearer " + apiKey);

                HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);
                ResponseEntity<Map> response = restTemplate.exchange(apiUrl, HttpMethod.POST, entity, Map.class);

                String rawJson = extractContentFromResponse(response.getBody());
                log.debug("VLM 原始返回: {}", rawJson);

                return parseJson(rawJson, targetType);
            } catch (Exception e) {
                lastException = e;
                log.warn("VLM 提取 {} 第 {} 次失败: {}", docType, attempt, e.getMessage());
            }
        }

        throw new VlmExtractionException(
                "VLM 提取 " + docType + " 失败，已重试 " + maxRetries + " 次", lastException);
    }

    private Map<String, Object> buildRequestBody(String systemPrompt, String userMessage) {
        Map<String, Object> systemMsg = new LinkedHashMap<>();
        systemMsg.put("role", "system");
        systemMsg.put("content", systemPrompt);

        Map<String, Object> userMsg = new LinkedHashMap<>();
        userMsg.put("role", "user");
        userMsg.put("content", userMessage);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", Arrays.asList(systemMsg, userMsg));
        body.put("temperature", temperature);
        return body;
    }

    @SuppressWarnings("unchecked")
    private String extractContentFromResponse(Map responseBody) {
        if (responseBody == null) {
            throw new VlmExtractionException("LLM 返回空响应", null);
        }
        List<Map<String, Object>> choices = (List<Map<String, Object>>) responseBody.get("choices");
        if (choices == null || choices.isEmpty()) {
            throw new VlmExtractionException("LLM 返回无 choices", null);
        }
        Map<String, Object> message = (Map<String, Object>) choices.get(0).get("message");
        return (String) message.get("content");
    }

    private <T> T parseJson(String raw, Class<T> targetType) throws JsonProcessingException {
        String cleaned = raw.trim();
        if (cleaned.startsWith("```json")) {
            cleaned = cleaned.substring(7);
        } else if (cleaned.startsWith("```")) {
            cleaned = cleaned.substring(3);
        }
        if (cleaned.endsWith("```")) {
            cleaned = cleaned.substring(0, cleaned.length() - 3);
        }
        cleaned = cleaned.trim();
        return objectMapper.readValue(cleaned, targetType);
    }

    // --- Mock data ---

    private static CommercialInvoice mockInvoice() {
        return new CommercialInvoice(
                "SHANGHAI IMPORT & EXPORT CO., LTD.",
                "GLOBAL TRADING GMBH",
                "INV-2024-00158",
                "2024-11-15",
                52800.00,
                "USD",
                200,
                "SHANGHAI",
                "HAMBURG",
                "ELECTRONIC COMPONENTS - MODEL X100"
        );
    }

    private static BillOfLading mockBillOfLading() {
        return new BillOfLading(
                "COSCO-SHA-2024-00789",
                "SHANGHAI IMPORT & EXPORT CO., LTD.",
                "GLOBAL TRADING GMBH",
                "GLOBAL TRADING GMBH",
                "COSCO SHIPPING NEBULA V.024E",
                "SHANGHAI",
                "HAMBURG",
                200,
                "ELECTRONIC COMPONENTS - MODEL X100",
                12500.50,
                "45 CBM"
        );
    }

    public static class VlmExtractionException extends RuntimeException {
        public VlmExtractionException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
