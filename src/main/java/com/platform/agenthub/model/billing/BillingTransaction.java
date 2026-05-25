package com.platform.agenthub.model.billing;

import com.fasterxml.jackson.annotation.JsonProperty;

public class BillingTransaction {

    @JsonProperty("transaction_id")
    private String transactionId;

    @JsonProperty("account_id")
    private String accountId;

    @JsonProperty("counterparty_account_id")
    private String counterpartyAccountId;

    @JsonProperty("type")
    private String type;

    @JsonProperty("amount")
    private long amount;

    @JsonProperty("balance_after")
    private long balanceAfter;

    @JsonProperty("plan_id")
    private String planId;

    @JsonProperty("task_id")
    private String taskId;

    @JsonProperty("agent_id")
    private String agentId;

    @JsonProperty("description")
    private String description;

    @JsonProperty("created_at")
    private String createdAt;

    public BillingTransaction() {}

    public String getTransactionId() { return transactionId; }
    public void setTransactionId(String transactionId) { this.transactionId = transactionId; }
    public String getAccountId() { return accountId; }
    public void setAccountId(String accountId) { this.accountId = accountId; }
    public String getCounterpartyAccountId() { return counterpartyAccountId; }
    public void setCounterpartyAccountId(String counterpartyAccountId) { this.counterpartyAccountId = counterpartyAccountId; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public long getAmount() { return amount; }
    public void setAmount(long amount) { this.amount = amount; }
    public long getBalanceAfter() { return balanceAfter; }
    public void setBalanceAfter(long balanceAfter) { this.balanceAfter = balanceAfter; }
    public String getPlanId() { return planId; }
    public void setPlanId(String planId) { this.planId = planId; }
    public String getTaskId() { return taskId; }
    public void setTaskId(String taskId) { this.taskId = taskId; }
    public String getAgentId() { return agentId; }
    public void setAgentId(String agentId) { this.agentId = agentId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
}
