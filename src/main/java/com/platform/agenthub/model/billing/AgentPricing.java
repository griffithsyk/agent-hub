package com.platform.agenthub.model.billing;

import com.fasterxml.jackson.annotation.JsonProperty;

public class AgentPricing {

    @JsonProperty("pricing_id")
    private String pricingId;

    @JsonProperty("agent_id")
    private String agentId;

    @JsonProperty("merchant_account_id")
    private String merchantAccountId;

    @JsonProperty("per_call_price")
    private long perCallPrice;

    @JsonProperty("currency")
    private String currency = "CNY";

    @JsonProperty("effective_from")
    private String effectiveFrom;

    @JsonProperty("effective_to")
    private String effectiveTo;

    @JsonProperty("created_at")
    private String createdAt;

    @JsonProperty("updated_at")
    private String updatedAt;

    public AgentPricing() {}

    public String getPricingId() { return pricingId; }
    public void setPricingId(String pricingId) { this.pricingId = pricingId; }
    public String getAgentId() { return agentId; }
    public void setAgentId(String agentId) { this.agentId = agentId; }
    public String getMerchantAccountId() { return merchantAccountId; }
    public void setMerchantAccountId(String merchantAccountId) { this.merchantAccountId = merchantAccountId; }
    public long getPerCallPrice() { return perCallPrice; }
    public void setPerCallPrice(long perCallPrice) { this.perCallPrice = perCallPrice; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getEffectiveFrom() { return effectiveFrom; }
    public void setEffectiveFrom(String effectiveFrom) { this.effectiveFrom = effectiveFrom; }
    public String getEffectiveTo() { return effectiveTo; }
    public void setEffectiveTo(String effectiveTo) { this.effectiveTo = effectiveTo; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}
