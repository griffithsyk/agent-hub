package com.platform.agenthub.exception;

public class InsufficientBalanceException extends RuntimeException {

    private final long currentBalance;
    private final long requiredAmount;

    public InsufficientBalanceException(long currentBalance, long requiredAmount) {
        super("余额不足: 当前 " + String.format("%.2f", currentBalance / 100.0)
                + " 元, 需要 " + String.format("%.2f", requiredAmount / 100.0) + " 元");
        this.currentBalance = currentBalance;
        this.requiredAmount = requiredAmount;
    }

    public long getCurrentBalance() { return currentBalance; }
    public long getRequiredAmount() { return requiredAmount; }
}
