package com.platform.agenthub.service.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.agent.AgentBid;
import com.platform.agenthub.model.trade.BillOfLading;
import com.platform.agenthub.model.trade.CommercialInvoice;
import com.platform.agenthub.model.trade.VerificationReport;
import com.platform.agenthub.service.CrossValidatorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class CrossValidatorAgent implements SubAgent {

    private static final Logger log = LoggerFactory.getLogger(CrossValidatorAgent.class);

    private final CrossValidatorService crossValidatorService;
    private final ObjectMapper objectMapper;

    public CrossValidatorAgent(CrossValidatorService crossValidatorService, ObjectMapper objectMapper) {
        this.crossValidatorService = crossValidatorService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String getAgentId() { return "cross_validator_v1"; }

    @Override
    public String getName() { return "单证交叉核验"; }

    @Override
    public String getCapability() { return "cross_validator"; }

    @Override
    public String getDescription() { return "对商业发票和提单进行交叉核验，检查收发货人一致性、数量校验、起运港一致性等规则"; }

    @Override
    public int getPriority() { return 9; }

    @Override
    public String getOutputKey() { return "verification_report"; }

    @Override
    public java.util.List<String> getRequiredCapabilities() { return Arrays.asList("invoice_ocr", "bl_ocr"); }

    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Object> execute(Map<String, Object> input) {
        try {
            Map<String, Object> invoiceMap = (Map<String, Object>) input.get("invoice");
            Map<String, Object> blMap = (Map<String, Object>) input.get("bill_of_lading");
            String sessionId = input.get("session_id") != null ? input.get("session_id").toString() : "unknown";

            CommercialInvoice invoice = objectMapper.convertValue(invoiceMap, CommercialInvoice.class);
            BillOfLading bl = objectMapper.convertValue(blMap, BillOfLading.class);

            log.info("CrossValidatorAgent 执行: sessionId={}", sessionId);
            VerificationReport report = crossValidatorService.verify(sessionId, invoice, bl);

            Map<String, Object> result = objectMapper.convertValue(report, Map.class);
            result.put("agent_id", getAgentId());
            return result;
        } catch (Exception e) {
            log.error("CrossValidatorAgent 执行失败", e);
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
        bid.setConfidence(0.95);
        bid.setEstimatedTimeMs(10);
        bid.setCurrentLoad(0);
        return bid;
    }
}
