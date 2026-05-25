package com.platform.agenthub.model.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 核验记录 — 在 VerificationReport 基础上增加时间和状态信息。
 */
public class VerificationRecord {

    @JsonProperty("session_id")
    private final String sessionId;
    @JsonProperty("invoice_no")
    private final String invoiceNo;
    @JsonProperty("bl_no")
    private final String blNo;
    @JsonProperty("passed")
    private final boolean passed;
    @JsonProperty("mismatch_count")
    private final int mismatchCount;
    @JsonProperty("summary")
    private final String summary;
    @JsonProperty("mismatches")
    private final java.util.List<com.platform.agenthub.model.trade.VerificationMismatch> mismatches;
    @JsonProperty("timestamp")
    private final String timestamp;
    @JsonProperty("processing_time_ms")
    private final long processingTimeMs;
    @JsonProperty("status")
    private final String status;

    public VerificationRecord(String sessionId, String invoiceNo, String blNo,
                              boolean passed, int mismatchCount, String summary,
                              java.util.List<com.platform.agenthub.model.trade.VerificationMismatch> mismatches,
                              long processingTimeMs, String status) {
        this.sessionId = sessionId;
        this.invoiceNo = invoiceNo;
        this.blNo = blNo;
        this.passed = passed;
        this.mismatchCount = mismatchCount;
        this.summary = summary;
        this.mismatches = mismatches;
        this.timestamp = java.time.Instant.now().toString();
        this.processingTimeMs = processingTimeMs;
        this.status = status;
    }

    public String getSessionId() { return sessionId; }
    public String getInvoiceNo() { return invoiceNo; }
    public String getBlNo() { return blNo; }
    public boolean isPassed() { return passed; }
    public int getMismatchCount() { return mismatchCount; }
    public String getSummary() { return summary; }
    public java.util.List<com.platform.agenthub.model.trade.VerificationMismatch> getMismatches() { return mismatches; }
    public String getTimestamp() { return timestamp; }
    public long getProcessingTimeMs() { return processingTimeMs; }
    public String getStatus() { return status; }
}
