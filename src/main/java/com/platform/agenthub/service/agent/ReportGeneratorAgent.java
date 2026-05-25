package com.platform.agenthub.service.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.agent.AgentBid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class ReportGeneratorAgent implements SubAgent {

    private static final Logger log = LoggerFactory.getLogger(ReportGeneratorAgent.class);

    private final ObjectMapper objectMapper;

    public ReportGeneratorAgent(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String getAgentId() { return "report_gen_v1"; }

    @Override
    public String getName() { return "核验报告生成"; }

    @Override
    public String getCapability() { return "report_generator"; }

    @Override
    public String getDescription() { return "根据交叉核验结果生成最终的结构化核验报告，包含风险等级评定和建议"; }

    @Override
    public int getPriority() { return 7; }

    @Override
    public String getOutputKey() { return "report"; }

    @Override
    public java.util.List<String> getRequiredCapabilities() { return Arrays.asList("cross_validator"); }

    @Override
    public Map<String, Object> execute(Map<String, Object> input) {
        try {
            Map<String, Object> report = (Map<String, Object>) input.get("verification_report");
            Map<String, Object> invoice = (Map<String, Object>) input.get("invoice");
            Map<String, Object> bl = (Map<String, Object>) input.get("bill_of_lading");

            boolean passed = report != null && Boolean.TRUE.equals(report.get("passed"));
            int mismatchCount = report != null && report.get("mismatch_count") != null
                    ? ((Number) report.get("mismatch_count")).intValue() : 0;

            log.info("ReportGeneratorAgent 执行: passed={}, mismatches={}", passed, mismatchCount);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("agent_id", getAgentId());
            result.put("risk_level", passed ? "LOW" : "HIGH");
            result.put("recommendation", passed
                    ? "所有核验规则均通过，单证一致性良好，建议放行。"
                    : "发现 " + mismatchCount + " 条不符点，建议人工复核后决定是否放行。");
            result.put("invoice_summary", invoice);
            result.put("bl_summary", bl);
            result.put("verification_details", report);
            result.put("generated_at", Instant.now().toString());
            return result;
        } catch (Exception e) {
            log.error("ReportGeneratorAgent 执行失败", e);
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
        bid.setConfidence(0.99);
        bid.setEstimatedTimeMs(5);
        bid.setCurrentLoad(0);
        return bid;
    }
}
