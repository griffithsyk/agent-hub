package com.platform.agenthub.model.billing;

import com.fasterxml.jackson.annotation.JsonProperty;

public class SettlementRecord {

    @JsonProperty("settlement_id")
    private String settlementId;

    @JsonProperty("merchant_account_id")
    private String merchantAccountId;

    @JsonProperty("period_start")
    private String periodStart;

    @JsonProperty("period_end")
    private String periodEnd;

    @JsonProperty("total_calls")
    private int totalCalls;

    @JsonProperty("gross_revenue")
    private long grossRevenue;

    @JsonProperty("commission_rate")
    private int commissionRate;

    @JsonProperty("commission_amount")
    private long commissionAmount;

    @JsonProperty("net_payout")
    private long netPayout;

    @JsonProperty("status")
    private String status = "PENDING";

    @JsonProperty("created_at")
    private String createdAt;

    @JsonProperty("paid_at")
    private String paidAt;

    public SettlementRecord() {}

    public String getSettlementId() { return settlementId; }
    public void setSettlementId(String settlementId) { this.settlementId = settlementId; }
    public String getMerchantAccountId() { return merchantAccountId; }
    public void setMerchantAccountId(String merchantAccountId) { this.merchantAccountId = merchantAccountId; }
    public String getPeriodStart() { return periodStart; }
    public void setPeriodStart(String periodStart) { this.periodStart = periodStart; }
    public String getPeriodEnd() { return periodEnd; }
    public void setPeriodEnd(String periodEnd) { this.periodEnd = periodEnd; }
    public int getTotalCalls() { return totalCalls; }
    public void setTotalCalls(int totalCalls) { this.totalCalls = totalCalls; }
    public long getGrossRevenue() { return grossRevenue; }
    public void setGrossRevenue(long grossRevenue) { this.grossRevenue = grossRevenue; }
    public int getCommissionRate() { return commissionRate; }
    public void setCommissionRate(int commissionRate) { this.commissionRate = commissionRate; }
    public long getCommissionAmount() { return commissionAmount; }
    public void setCommissionAmount(long commissionAmount) { this.commissionAmount = commissionAmount; }
    public long getNetPayout() { return netPayout; }
    public void setNetPayout(long netPayout) { this.netPayout = netPayout; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public String getPaidAt() { return paidAt; }
    public void setPaidAt(String paidAt) { this.paidAt = paidAt; }
}
