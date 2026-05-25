package com.platform.agenthub.store;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.billing.SettlementRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class SettlementStore {

    private static final Logger log = LoggerFactory.getLogger(SettlementStore.class);

    private final ObjectMapper objectMapper;
    private final File storageFile;
    private final List<SettlementRecord> settlements = new ArrayList<>();

    public SettlementStore(ObjectMapper objectMapper, String storagePath) {
        this.objectMapper = objectMapper;
        this.storageFile = new File(storagePath);
    }

    public synchronized void load() {
        if (!storageFile.exists()) {
            log.info("No settlements file at {}, starting empty", storageFile.getAbsolutePath());
            return;
        }
        try {
            List<SettlementRecord> loaded = objectMapper.readValue(
                    storageFile, new TypeReference<List<SettlementRecord>>() {});
            settlements.clear();
            settlements.addAll(loaded);
            log.info("Loaded {} settlements from {}", loaded.size(), storageFile.getAbsolutePath());
        } catch (Exception e) {
            log.error("Failed to load settlements from {}", storageFile.getAbsolutePath(), e);
        }
    }

    public synchronized void add(SettlementRecord record) {
        settlements.add(record);
        persist();
        log.info("Added settlement: id={}, merchant={}, netPayout={}",
                record.getSettlementId(), record.getMerchantAccountId(), record.getNetPayout());
    }

    public synchronized SettlementRecord update(String settlementId, SettlementRecord updated) {
        for (int i = 0; i < settlements.size(); i++) {
            if (settlements.get(i).getSettlementId().equals(settlementId)) {
                settlements.set(i, updated);
                persist();
                return updated;
            }
        }
        return null;
    }

    public synchronized SettlementRecord findById(String settlementId) {
        for (SettlementRecord record : settlements) {
            if (record.getSettlementId().equals(settlementId)) return record;
        }
        return null;
    }

    public synchronized List<SettlementRecord> findByMerchantAccountId(String merchantAccountId) {
        List<SettlementRecord> result = new ArrayList<>();
        for (SettlementRecord record : settlements) {
            if (merchantAccountId.equals(record.getMerchantAccountId())) result.add(record);
        }
        Collections.reverse(result);
        return Collections.unmodifiableList(result);
    }

    public synchronized List<SettlementRecord> findByStatus(String status) {
        List<SettlementRecord> result = new ArrayList<>();
        for (SettlementRecord record : settlements) {
            if (status.equals(record.getStatus())) result.add(record);
        }
        return Collections.unmodifiableList(result);
    }

    public synchronized List<SettlementRecord> getAll() {
        List<SettlementRecord> copy = new ArrayList<>(settlements);
        Collections.reverse(copy);
        return Collections.unmodifiableList(copy);
    }

    private void persist() {
        try {
            File parent = storageFile.getParentFile();
            if (parent != null && !parent.exists()) { parent.mkdirs(); }
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(storageFile, settlements);
        } catch (Exception e) {
            log.error("Failed to persist settlements to {}", storageFile.getAbsolutePath(), e);
        }
    }
}
