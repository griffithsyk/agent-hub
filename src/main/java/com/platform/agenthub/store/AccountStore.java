package com.platform.agenthub.store;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.billing.Account;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class AccountStore {

    private static final Logger log = LoggerFactory.getLogger(AccountStore.class);

    private final ObjectMapper objectMapper;
    private final File storageFile;
    private final List<Account> accounts = new ArrayList<>();

    public AccountStore(ObjectMapper objectMapper, String storagePath) {
        this.objectMapper = objectMapper;
        this.storageFile = new File(storagePath);
    }

    public synchronized void load() {
        if (!storageFile.exists()) {
            log.info("No accounts file at {}, starting empty", storageFile.getAbsolutePath());
            return;
        }
        try {
            List<Account> loaded = objectMapper.readValue(
                    storageFile, new TypeReference<List<Account>>() {});
            accounts.clear();
            accounts.addAll(loaded);
            log.info("Loaded {} accounts from {}", loaded.size(), storageFile.getAbsolutePath());
        } catch (Exception e) {
            log.error("Failed to load accounts from {}", storageFile.getAbsolutePath(), e);
        }
    }

    public synchronized void add(Account account) {
        accounts.add(account);
        persist();
        log.info("Added account: id={}, userName={}, role={}", account.getAccountId(), account.getUserName(), account.getRole());
    }

    public synchronized Account update(String accountId, Account updated) {
        for (int i = 0; i < accounts.size(); i++) {
            if (accounts.get(i).getAccountId().equals(accountId)) {
                accounts.set(i, updated);
                persist();
                return updated;
            }
        }
        return null;
    }

    public synchronized Account findByAccountId(String accountId) {
        for (Account account : accounts) {
            if (account.getAccountId().equals(accountId)) return account;
        }
        return null;
    }

    public synchronized Account findByUserName(String userName) {
        for (Account account : accounts) {
            if (account.getUserName().equals(userName)) return account;
        }
        return null;
    }

    public synchronized Account findByMerchantName(String merchantName) {
        for (Account account : accounts) {
            if (merchantName.equals(account.getMerchantName())) return account;
        }
        return null;
    }

    public synchronized List<Account> getAll() {
        return Collections.unmodifiableList(new ArrayList<>(accounts));
    }

    public synchronized List<Account> findByRole(String role) {
        List<Account> result = new ArrayList<>();
        for (Account account : accounts) {
            if (role.equals(account.getRole())) result.add(account);
        }
        return Collections.unmodifiableList(result);
    }

    private void persist() {
        try {
            File parent = storageFile.getParentFile();
            if (parent != null && !parent.exists()) { parent.mkdirs(); }
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(storageFile, accounts);
        } catch (Exception e) {
            log.error("Failed to persist accounts to {}", storageFile.getAbsolutePath(), e);
        }
    }
}
