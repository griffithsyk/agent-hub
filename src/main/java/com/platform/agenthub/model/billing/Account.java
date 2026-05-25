package com.platform.agenthub.model.billing;

import com.fasterxml.jackson.annotation.JsonProperty;

public class Account {

    @JsonProperty("account_id")
    private String accountId;

    @JsonProperty("user_name")
    private String userName;

    @JsonProperty("role")
    private String role;

    @JsonProperty("merchant_name")
    private String merchantName;

    @JsonProperty("balance")
    private long balance;

    @JsonProperty("credit_limit")
    private long creditLimit;

    @JsonProperty("status")
    private String status = "ACTIVE";

    @JsonProperty("created_at")
    private String createdAt;

    @JsonProperty("updated_at")
    private String updatedAt;

    public Account() {}

    public String getAccountId() { return accountId; }
    public void setAccountId(String accountId) { this.accountId = accountId; }
    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getMerchantName() { return merchantName; }
    public void setMerchantName(String merchantName) { this.merchantName = merchantName; }
    public long getBalance() { return balance; }
    public void setBalance(long balance) { this.balance = balance; }
    public long getCreditLimit() { return creditLimit; }
    public void setCreditLimit(long creditLimit) { this.creditLimit = creditLimit; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}
