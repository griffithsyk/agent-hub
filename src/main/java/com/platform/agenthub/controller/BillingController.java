package com.platform.agenthub.controller;

import com.platform.agenthub.model.billing.Account;
import com.platform.agenthub.model.billing.AgentPricing;
import com.platform.agenthub.model.billing.BillingTransaction;
import com.platform.agenthub.model.billing.PlatformBillingConfig;
import com.platform.agenthub.model.billing.SettlementRecord;
import com.platform.agenthub.service.billing.AccountService;
import com.platform.agenthub.service.billing.BillingService;
import com.platform.agenthub.service.billing.SettlementService;
import com.platform.agenthub.store.AgentPricingStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/billing")
public class BillingController {

    private static final Logger log = LoggerFactory.getLogger(BillingController.class);

    private final AccountService accountService;
    private final BillingService billingService;
    private final SettlementService settlementService;
    private final AgentPricingStore pricingStore;

    public BillingController(AccountService accountService,
                             BillingService billingService,
                             SettlementService settlementService,
                             AgentPricingStore pricingStore) {
        this.accountService = accountService;
        this.billingService = billingService;
        this.settlementService = settlementService;
        this.pricingStore = pricingStore;
    }

    // --- Account ---

    @GetMapping("/accounts")
    public ResponseEntity<List<Account>> listAccounts() {
        return ResponseEntity.ok(accountService.getAllAccounts());
    }

    @PostMapping("/accounts")
    public ResponseEntity<?> createAccount(@RequestBody Map<String, Object> body) {
        String userName = (String) body.getOrDefault("user_name", "");
        String role = (String) body.getOrDefault("role", "USER");
        String merchantName = (String) body.getOrDefault("merchant_name", null);
        if (userName.isEmpty()) {
            return ResponseEntity.badRequest().body(Collections.singletonMap("error", "user_name is required"));
        }
        Account account = accountService.createAccount(userName, role, merchantName);
        return ResponseEntity.ok(account);
    }

    @GetMapping("/accounts/{id}")
    public ResponseEntity<?> getAccount(@PathVariable String id) {
        Account account = accountService.findByAccountId(id);
        if (account == null) {
            return ResponseEntity.status(404).body(Collections.singletonMap("error", "账户不存在"));
        }
        return ResponseEntity.ok(account);
    }

    @PostMapping("/accounts/{id}/recharge")
    public ResponseEntity<?> recharge(@PathVariable String id, @RequestBody Map<String, Object> body) {
        Object amountObj = body.get("amount_in_fen");
        if (amountObj == null) {
            return ResponseEntity.badRequest().body(Collections.singletonMap("error", "amount_in_fen is required"));
        }
        long amount;
        if (amountObj instanceof Number) {
            amount = ((Number) amountObj).longValue();
        } else {
            amount = Long.parseLong(amountObj.toString());
        }
        try {
            Account account = accountService.recharge(id, amount);
            return ResponseEntity.ok(account);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Collections.singletonMap("error", e.getMessage()));
        }
    }

    // --- Pricing ---

    @GetMapping("/pricing")
    public ResponseEntity<List<AgentPricing>> listPricing() {
        return ResponseEntity.ok(pricingStore.getAll());
    }

    @GetMapping("/pricing/agent/{agentId}")
    public ResponseEntity<?> getAgentPricing(@PathVariable String agentId) {
        AgentPricing pricing = pricingStore.findActiveByAgentId(agentId);
        if (pricing == null) {
            return ResponseEntity.ok(Collections.singletonMap("pricing", (Object) null));
        }
        return ResponseEntity.ok(pricing);
    }

    @PostMapping("/pricing")
    public ResponseEntity<?> setPricing(@RequestBody Map<String, Object> body) {
        String agentId = (String) body.getOrDefault("agent_id", "");
        String merchantAccountId = (String) body.getOrDefault("merchant_account_id", "");
        Object priceObj = body.get("per_call_price");
        if (agentId.isEmpty() || merchantAccountId.isEmpty() || priceObj == null) {
            return ResponseEntity.badRequest().body(Collections.singletonMap("error",
                    "agent_id, merchant_account_id and per_call_price are required"));
        }
        long price;
        if (priceObj instanceof Number) {
            price = ((Number) priceObj).longValue();
        } else {
            price = Long.parseLong(priceObj.toString());
        }

        AgentPricing existing = pricingStore.findActiveByAgentId(agentId);
        if (existing != null) {
            existing.setEffectiveTo(Instant.now().toString());
        }

        AgentPricing pricing = new AgentPricing();
        pricing.setPricingId(UUID.randomUUID().toString());
        pricing.setAgentId(agentId);
        pricing.setMerchantAccountId(merchantAccountId);
        pricing.setPerCallPrice(price);
        pricing.setEffectiveFrom(Instant.now().toString());
        pricing.setCreatedAt(Instant.now().toString());
        pricing.setUpdatedAt(Instant.now().toString());
        pricingStore.add(pricing);
        return ResponseEntity.ok(pricing);
    }

    // --- Transactions ---

    @GetMapping("/transactions")
    public ResponseEntity<List<BillingTransaction>> listTransactions() {
        return ResponseEntity.ok(billingService.getAllTransactions());
    }

    @GetMapping("/transactions/account/{id}")
    public ResponseEntity<List<BillingTransaction>> transactionsByAccount(@PathVariable String id) {
        return ResponseEntity.ok(billingService.getTransactionsByAccount(id));
    }

    @GetMapping("/transactions/plan/{planId}")
    public ResponseEntity<List<BillingTransaction>> transactionsByPlan(@PathVariable String planId) {
        return ResponseEntity.ok(billingService.getTransactionsByPlan(planId));
    }

    @GetMapping("/transactions/account/{id}/type/{type}")
    public ResponseEntity<List<BillingTransaction>> transactionsByType(
            @PathVariable String id, @PathVariable String type) {
        return ResponseEntity.ok(billingService.getTransactionsByAccountAndType(id, type));
    }

    // --- Settlement ---

    @GetMapping("/settlements")
    public ResponseEntity<List<SettlementRecord>> listSettlements() {
        return ResponseEntity.ok(settlementService.getAllSettlements());
    }

    @GetMapping("/settlements/merchant/{id}")
    public ResponseEntity<List<SettlementRecord>> settlementsByMerchant(@PathVariable String id) {
        return ResponseEntity.ok(settlementService.getSettlementsByMerchant(id));
    }

    @GetMapping("/settlements/pending")
    public ResponseEntity<List<SettlementRecord>> pendingSettlements() {
        return ResponseEntity.ok(settlementService.getPendingSettlements());
    }

    @PostMapping("/settlements/run")
    public ResponseEntity<?> runSettlement(@RequestBody Map<String, Object> body) {
        String periodStart = (String) body.get("period_start");
        String periodEnd = (String) body.get("period_end");
        if (periodStart == null || periodEnd == null) {
            return ResponseEntity.badRequest().body(Collections.singletonMap("error",
                    "period_start and period_end are required"));
        }
        List<SettlementRecord> records = settlementService.runSettlement(periodStart, periodEnd);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("settlement_count", records.size());
        result.put("settlements", records);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/settlements/{id}/pay")
    public ResponseEntity<?> paySettlement(@PathVariable String id) {
        try {
            SettlementRecord record = settlementService.markAsPaid(id);
            return ResponseEntity.ok(record);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Collections.singletonMap("error", e.getMessage()));
        }
    }

    // --- Config ---

    @GetMapping("/config")
    public ResponseEntity<PlatformBillingConfig> getConfig() {
        return ResponseEntity.ok(billingService.getPlatformConfig());
    }

    @PutMapping("/config")
    public ResponseEntity<?> updateConfig(@RequestBody Map<String, Object> body) {
        int commissionRate = body.containsKey("commission_rate")
                ? ((Number) body.get("commission_rate")).intValue() : billingService.getPlatformConfig().getCommissionRate();
        long llmFee = body.containsKey("llm_planning_fee")
                ? ((Number) body.get("llm_planning_fee")).longValue() : billingService.getPlatformConfig().getLlmPlanningFee();
        long minBalance = body.containsKey("min_balance_to_execute")
                ? ((Number) body.get("min_balance_to_execute")).longValue() : billingService.getPlatformConfig().getMinBalanceToExecute();
        PlatformBillingConfig config = billingService.updatePlatformConfig(commissionRate, llmFee, minBalance);
        return ResponseEntity.ok(config);
    }

    // --- Dashboard ---

    @GetMapping("/dashboard")
    public ResponseEntity<Map<String, Object>> dashboard() {
        return ResponseEntity.ok(billingService.getDashboardStats());
    }
}
