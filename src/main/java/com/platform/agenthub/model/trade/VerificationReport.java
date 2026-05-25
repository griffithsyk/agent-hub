package com.platform.agenthub.model.trade;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class VerificationReport {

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
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    @JsonProperty("mismatches")
    private final List<VerificationMismatch> mismatches;
    @JsonProperty("summary")
    private final String summary;

    public VerificationReport(@JsonProperty("session_id") String sessionId,
                              @JsonProperty("invoice_no") String invoiceNo,
                              @JsonProperty("bl_no") String blNo,
                              @JsonProperty("passed") boolean passed,
                              @JsonProperty("mismatch_count") int mismatchCount,
                              @JsonProperty("mismatches") List<VerificationMismatch> mismatches,
                              @JsonProperty("summary") String summary) {
        this.sessionId = sessionId;
        this.invoiceNo = invoiceNo;
        this.blNo = blNo;
        this.passed = passed;
        this.mismatchCount = mismatchCount;
        this.mismatches = mismatches;
        this.summary = summary;
    }

    public String getSessionId() { return sessionId; }
    public String getInvoiceNo() { return invoiceNo; }
    public String getBlNo() { return blNo; }
    public boolean isPassed() { return passed; }
    public int getMismatchCount() { return mismatchCount; }
    public List<VerificationMismatch> getMismatches() { return mismatches; }
    public String getSummary() { return summary; }
}
