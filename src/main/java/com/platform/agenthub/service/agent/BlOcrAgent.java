package com.platform.agenthub.service.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.agent.AgentBid;
import com.platform.agenthub.model.trade.BillOfLading;
import com.platform.agenthub.service.VlmExtractorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class BlOcrAgent implements SubAgent {

    private static final Logger log = LoggerFactory.getLogger(BlOcrAgent.class);

    private final VlmExtractorService vlmExtractorService;
    private final ObjectMapper objectMapper;

    @Value("${vlm.extractor.mock:true}")
    private boolean mockMode;

    public BlOcrAgent(VlmExtractorService vlmExtractorService, ObjectMapper objectMapper) {
        this.vlmExtractorService = vlmExtractorService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String getAgentId() { return "bl_ocr_v1"; }

    @Override
    public String getName() { return "提单OCR提取"; }

    @Override
    public String getCapability() { return "bl_ocr"; }

    @Override
    public String getDescription() { return "从提单(Bill of Lading)图像或PDF中提取结构化数据，包括发货人、收货人、船名、港口等"; }

    @Override
    public int getPriority() { return 8; }

    @Override
    public String getOutputKey() { return "bill_of_lading"; }

    @Override
    public java.util.List<String> getContextKeys() { return Arrays.asList("bl_image_url"); }

    @Override
    public Map<String, Object> execute(Map<String, Object> input) {
        try {
            String imageUrl = input.get("image_url") != null ? input.get("image_url").toString() : "";
            log.info("BlOcrAgent 执行: imageUrl={}", imageUrl);
            BillOfLading bl = vlmExtractorService.extractBillOfLading(imageUrl);
            Map<String, Object> result = objectMapper.convertValue(bl, Map.class);
            result.put("agent_id", getAgentId());
            return result;
        } catch (Exception e) {
            log.error("BlOcrAgent 执行失败", e);
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("error", e.getMessage());
            error.put("agent_id", getAgentId());
            return error;
        }
    }

    @Override
    public AgentBid estimateBid(String taskId, Map<String, Object> input) {
        AgentBid bid = new AgentBid();
        bid.setBidId(java.util.UUID.randomUUID().toString());
        bid.setTaskId(taskId);
        bid.setAgentId(getAgentId());
        bid.setAgentName(getName());
        bid.setConfidence(0.85);
        bid.setEstimatedTimeMs(mockMode ? 5 : 500);
        bid.setCurrentLoad(0);
        return bid;
    }
}
