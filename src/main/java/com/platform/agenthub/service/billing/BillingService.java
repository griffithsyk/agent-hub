package com.platform.agenthub.service.billing;

import com.platform.agenthub.model.billing.AgentPricing;
import com.platform.agenthub.model.billing.BillingTransaction;
import com.platform.agenthub.model.billing.PlatformBillingConfig;
import com.platform.agenthub.model.billing.SettlementRecord;
import com.platform.agenthub.store.AgentPricingStore;
import com.platform.agenthub.store.BillingTransactionStore;
import com.platform.agenthub.store.PlatformBillingConfigStore;
import com.platform.agenthub.store.SettlementStore;
import com.platform.agenthub.store.AccountStore;
import com.platform.agenthub.model.billing.Account;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

@Service
public class BillingService {

    private static final Logger log = LoggerFactory.getLogger(BillingService.class);

    private final AccountService accountService;
    private final AgentPricingStore pricingStore;
    private final BillingTransactionStore transactionStore;
    private final PlatformBillingConfigStore configStore;
    private final SettlementStore settlementStore;
    private final AccountStore accountStore;

    public BillingService(AccountService accountService,
                          AgentPricingStore pricingStore,
                          BillingTransactionStore transactionStore,
                          PlatformBillingConfigStore configStore,
                          SettlementStore settlementStore,
                          AccountStore accountStore) {
        this.accountService = accountService;
        this.pricingStore = pricingStore;
        this.transactionStore = transactionStore;
        this.configStore = configStore;
        this.settlementStore = settlementStore;
        this.accountStore = accountStore;
    }

    public long estimatePlanCost(String userAccountId, List<String> capabilities) {
        long total = 0;
        for (String capability : capabilities) {
            List<AgentPricing> pricings = pricingStore.getAll();
            long maxPrice = 0;
            for (AgentPricing p : pricings) {
                if (p.getEffectiveTo() == null && p.getPerCallPrice() > maxPrice) {
                    maxPrice = p.getPerCallPrice();
                }
            }
            total += maxPrice;
        }
        total += getPlatformConfig().getLlmPlanningFee();
        return total;
    }

    public void chargeForPlanning(String userAccountId, String planId) {
        PlatformBillingConfig config = getPlatformConfig();
        long fee = config.getLlmPlanningFee();
        if (fee <= 0) return;
        try {
            accountService.debit(userAccountId, fee, null, planId, null, null,
                    "LLM 规划费");
        } catch (Exception e) {
            log.error("LLM 规划费扣费失败: userAccountId={}, planId={}", userAccountId, planId, e);
        }
    }

    public void chargeForTask(String userAccountId, String planId, String taskId, String agentId) {
        if (userAccountId == null || userAccountId.isEmpty()) return;
        AgentPricing pricing = pricingStore.findActiveByAgentId(agentId);
        if (pricing == null) {
            log.warn("未找到智能体定价，跳过扣费: agentId={}", agentId);
            return;
        }

        long price = pricing.getPerCallPrice();
        String desc = "任务调用: agent=" + agentId;

        try {
            accountService.debit(userAccountId, price, pricing.getMerchantAccountId(),
                    planId, taskId, agentId, desc);
        } catch (Exception e) {
            log.error("任务扣费失败: userAccountId={}, planId={}, taskId={}, agentId={}",
                    userAccountId, planId, taskId, agentId, e);
        }
    }

    public void handleFailedTask(String userAccountId, String planId, String taskId) {
        if (userAccountId == null || userAccountId.isEmpty()) return;
        log.info("任务失败，不收费: planId={}, taskId={}", planId, taskId);
    }

    public long calculateCommission(long grossAmount, int commissionRate) {
        return grossAmount * commissionRate / 100;
    }

    public List<BillingTransaction> getTransactionsByAccount(String accountId) {
        return transactionStore.findByAccountId(accountId);
    }

    public List<BillingTransaction> getTransactionsByAccountAndType(String accountId, String type) {
        return transactionStore.findByAccountIdAndType(accountId, type);
    }

    public List<BillingTransaction> getTransactionsByPlan(String planId) {
        return transactionStore.findByPlanId(planId);
    }

    public List<BillingTransaction> getTransactionsByDateRange(String accountId, String from, String to) {
        return transactionStore.findByAccountIdAndDateRange(accountId, from, to);
    }

    public List<BillingTransaction> getAllTransactions() {
        return transactionStore.getAll();
    }

    public PlatformBillingConfig getPlatformConfig() {
        return configStore.get();
    }

    public PlatformBillingConfig updatePlatformConfig(int commissionRate, long llmPlanningFee, long minBalance) {
        PlatformBillingConfig config = configStore.get();
        config.setCommissionRate(commissionRate);
        config.setLlmPlanningFee(llmPlanningFee);
        config.setMinBalanceToExecute(minBalance);
        config.setUpdatedAt(Instant.now().toString());
        return configStore.save(config);
    }

    public Map<String, Object> getDashboardStats() {
        Map<String, Object> stats = new LinkedHashMap<>();
        List<Account> accounts = accountStore.getAll();
        long totalBalance = 0;
        int userCount = 0;
        int merchantCount = 0;
        for (Account acc : accounts) {
            totalBalance += acc.getBalance();
            if ("USER".equals(acc.getRole())) userCount++;
            if ("MERCHANT".equals(acc.getRole())) merchantCount++;
        }

        List<BillingTransaction> allTx = transactionStore.getAll();
        long totalCharged = 0;
        long totalRecharged = 0;
        int chargeCount = 0;
        for (BillingTransaction tx : allTx) {
            if ("CHARGE".equals(tx.getType())) {
                totalCharged += Math.abs(tx.getAmount());
                chargeCount++;
            } else if ("RECHARGE".equals(tx.getType())) {
                totalRecharged += tx.getAmount();
            }
        }

        stats.put("total_accounts", accounts.size());
        stats.put("user_count", userCount);
        stats.put("merchant_count", merchantCount);
        stats.put("total_balance", totalBalance);
        stats.put("total_charged", totalCharged);
        stats.put("total_recharged", totalRecharged);
        stats.put("charge_count", chargeCount);
        stats.put("pending_settlements", settlementStore.findByStatus("PENDING").size());
        return stats;
    }
}
