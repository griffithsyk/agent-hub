package com.platform.agenthub.service.billing;

import com.platform.agenthub.model.billing.BillingTransaction;
import com.platform.agenthub.model.billing.PlatformBillingConfig;
import com.platform.agenthub.model.billing.SettlementRecord;
import com.platform.agenthub.store.BillingTransactionStore;
import com.platform.agenthub.store.PlatformBillingConfigStore;
import com.platform.agenthub.store.SettlementStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

@Service
public class SettlementService {

    private static final Logger log = LoggerFactory.getLogger(SettlementService.class);

    private final SettlementStore settlementStore;
    private final BillingTransactionStore transactionStore;
    private final AccountService accountService;
    private final PlatformBillingConfigStore configStore;

    public SettlementService(SettlementStore settlementStore,
                             BillingTransactionStore transactionStore,
                             AccountService accountService,
                             PlatformBillingConfigStore configStore) {
        this.settlementStore = settlementStore;
        this.transactionStore = transactionStore;
        this.accountService = accountService;
        this.configStore = configStore;
    }

    public List<SettlementRecord> runSettlement(String periodStart, String periodEnd) {
        PlatformBillingConfig config = configStore.get();
        int commissionRate = config.getCommissionRate();

        Map<String, List<BillingTransaction>> merchantCharges = new LinkedHashMap<>();
        List<BillingTransaction> allTx = transactionStore.getAll();
        for (BillingTransaction tx : allTx) {
            if (!"CHARGE".equals(tx.getType())) continue;
            if (tx.getCreatedAt() == null) continue;
            if (tx.getCreatedAt().compareTo(periodStart) < 0) continue;
            if (tx.getCreatedAt().compareTo(periodEnd) > 0) continue;
            String merchantId = tx.getCounterpartyAccountId();
            if (merchantId == null || merchantId.isEmpty()) continue;
            merchantCharges.computeIfAbsent(merchantId, k -> new ArrayList<>()).add(tx);
        }

        List<SettlementRecord> results = new ArrayList<>();
        for (Map.Entry<String, List<BillingTransaction>> entry : merchantCharges.entrySet()) {
            String merchantId = entry.getKey();
            List<BillingTransaction> charges = entry.getValue();

            long grossRevenue = 0;
            for (BillingTransaction tx : charges) {
                grossRevenue += Math.abs(tx.getAmount());
            }

            long commission = grossRevenue * commissionRate / 100;
            long netPayout = grossRevenue - commission;

            SettlementRecord record = new SettlementRecord();
            record.setSettlementId(UUID.randomUUID().toString());
            record.setMerchantAccountId(merchantId);
            record.setPeriodStart(periodStart);
            record.setPeriodEnd(periodEnd);
            record.setTotalCalls(charges.size());
            record.setGrossRevenue(grossRevenue);
            record.setCommissionRate(commissionRate);
            record.setCommissionAmount(commission);
            record.setNetPayout(netPayout);
            record.setStatus("PENDING");
            record.setCreatedAt(Instant.now().toString());
            settlementStore.add(record);
            results.add(record);

            log.info("生成结算: merchant={}, calls={}, gross={}, commission={}, net={}",
                    merchantId, charges.size(), grossRevenue, commission, netPayout);
        }
        return results;
    }

    public SettlementRecord markAsPaid(String settlementId) {
        SettlementRecord record = settlementStore.findById(settlementId);
        if (record == null) {
            throw new IllegalArgumentException("结算记录不存在: " + settlementId);
        }
        if ("PAID".equals(record.getStatus())) {
            throw new IllegalStateException("结算已支付: " + settlementId);
        }

        accountService.credit(record.getMerchantAccountId(), record.getNetPayout(),
                null, "MERCHANT_PAYOUT",
                "结算支付: " + record.getPeriodStart() + " ~ " + record.getPeriodEnd());

        record.setStatus("PAID");
        record.setPaidAt(Instant.now().toString());
        settlementStore.update(settlementId, record);

        log.info("结算已支付: id={}, merchant={}, netPayout={}",
                settlementId, record.getMerchantAccountId(), record.getNetPayout());
        return record;
    }

    public List<SettlementRecord> getSettlementsByMerchant(String merchantAccountId) {
        return settlementStore.findByMerchantAccountId(merchantAccountId);
    }

    public List<SettlementRecord> getPendingSettlements() {
        return settlementStore.findByStatus("PENDING");
    }

    public List<SettlementRecord> getAllSettlements() {
        return settlementStore.getAll();
    }
}
