package com.platform.agenthub.store;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.billing.BillingTransaction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class BillingTransactionStore {

    private static final Logger log = LoggerFactory.getLogger(BillingTransactionStore.class);

    private final ObjectMapper objectMapper;
    private final File storageFile;
    private final List<BillingTransaction> transactions = new ArrayList<>();

    public BillingTransactionStore(ObjectMapper objectMapper, String storagePath) {
        this.objectMapper = objectMapper;
        this.storageFile = new File(storagePath);
    }

    public synchronized void load() {
        if (!storageFile.exists()) {
            log.info("No billing transactions file at {}, starting empty", storageFile.getAbsolutePath());
            return;
        }
        try {
            List<BillingTransaction> loaded = objectMapper.readValue(
                    storageFile, new TypeReference<List<BillingTransaction>>() {});
            transactions.clear();
            transactions.addAll(loaded);
            log.info("Loaded {} billing transactions from {}", loaded.size(), storageFile.getAbsolutePath());
        } catch (Exception e) {
            log.error("Failed to load billing transactions from {}", storageFile.getAbsolutePath(), e);
        }
    }

    public synchronized void add(BillingTransaction transaction) {
        transactions.add(transaction);
        persist();
        log.info("Added billing transaction: id={}, type={}, amount={}, account={}",
                transaction.getTransactionId(), transaction.getType(),
                transaction.getAmount(), transaction.getAccountId());
    }

    public synchronized BillingTransaction findByTransactionId(String transactionId) {
        for (BillingTransaction tx : transactions) {
            if (tx.getTransactionId().equals(transactionId)) return tx;
        }
        return null;
    }

    public synchronized List<BillingTransaction> findByAccountId(String accountId) {
        List<BillingTransaction> result = new ArrayList<>();
        for (BillingTransaction tx : transactions) {
            if (accountId.equals(tx.getAccountId())) result.add(tx);
        }
        Collections.reverse(result);
        return Collections.unmodifiableList(result);
    }

    public synchronized List<BillingTransaction> findByAccountIdAndType(String accountId, String type) {
        List<BillingTransaction> result = new ArrayList<>();
        for (BillingTransaction tx : transactions) {
            if (accountId.equals(tx.getAccountId()) && type.equals(tx.getType())) result.add(tx);
        }
        Collections.reverse(result);
        return Collections.unmodifiableList(result);
    }

    public synchronized List<BillingTransaction> findByPlanId(String planId) {
        List<BillingTransaction> result = new ArrayList<>();
        for (BillingTransaction tx : transactions) {
            if (planId.equals(tx.getPlanId())) result.add(tx);
        }
        return Collections.unmodifiableList(result);
    }

    public synchronized List<BillingTransaction> findByAccountIdAndDateRange(
            String accountId, String from, String to) {
        List<BillingTransaction> result = new ArrayList<>();
        for (BillingTransaction tx : transactions) {
            if (!accountId.equals(tx.getAccountId())) continue;
            String createdAt = tx.getCreatedAt();
            if (createdAt == null) continue;
            if (from != null && createdAt.compareTo(from) < 0) continue;
            if (to != null && createdAt.compareTo(to) > 0) continue;
            result.add(tx);
        }
        Collections.reverse(result);
        return Collections.unmodifiableList(result);
    }

    public synchronized List<BillingTransaction> getAll() {
        List<BillingTransaction> copy = new ArrayList<>(transactions);
        Collections.reverse(copy);
        return Collections.unmodifiableList(copy);
    }

    private void persist() {
        try {
            File parent = storageFile.getParentFile();
            if (parent != null && !parent.exists()) { parent.mkdirs(); }
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(storageFile, transactions);
        } catch (Exception e) {
            log.error("Failed to persist billing transactions to {}", storageFile.getAbsolutePath(), e);
        }
    }
}
