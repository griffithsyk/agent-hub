package com.platform.agenthub.model.billing;

import com.fasterxml.jackson.annotation.JsonProperty;

public class PlatformBillingConfig {

    @JsonProperty("config_id")
    private String configId = "default";

    @JsonProperty("commission_rate")
    private int commissionRate = 10;

    @JsonProperty("llm_planning_fee")
    private long llmPlanningFee = 100;

    @JsonProperty("currency")
    private String currency = "CNY";

    @JsonProperty("min_balance_to_execute")
    private long minBalanceToExecute = 0;

    @JsonProperty("settlement_day_of_month")
    private int settlementDayOfMonth = 1;

    @JsonProperty("updated_at")
    private String updatedAt;

    public PlatformBillingConfig() {}

    public String getConfigId() { return configId; }
    public void setConfigId(String configId) { this.configId = configId; }
    public int getCommissionRate() { return commissionRate; }
    public void setCommissionRate(int commissionRate) { this.commissionRate = commissionRate; }
    public long getLlmPlanningFee() { return llmPlanningFee; }
    public void setLlmPlanningFee(long llmPlanningFee) { this.llmPlanningFee = llmPlanningFee; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public long getMinBalanceToExecute() { return minBalanceToExecute; }
    public void setMinBalanceToExecute(long minBalanceToExecute) { this.minBalanceToExecute = minBalanceToExecute; }
    public int getSettlementDayOfMonth() { return settlementDayOfMonth; }
    public void setSettlementDayOfMonth(int settlementDayOfMonth) { this.settlementDayOfMonth = settlementDayOfMonth; }
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}
