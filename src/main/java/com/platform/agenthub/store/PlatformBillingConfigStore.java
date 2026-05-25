package com.platform.agenthub.store;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.billing.PlatformBillingConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;

public class PlatformBillingConfigStore {

    private static final Logger log = LoggerFactory.getLogger(PlatformBillingConfigStore.class);

    private final ObjectMapper objectMapper;
    private final File storageFile;
    private PlatformBillingConfig config;

    public PlatformBillingConfigStore(ObjectMapper objectMapper, String storagePath) {
        this.objectMapper = objectMapper;
        this.storageFile = new File(storagePath);
    }

    public synchronized PlatformBillingConfig load() {
        if (!storageFile.exists()) {
            config = new PlatformBillingConfig();
            log.info("No billing config file at {}, using defaults", storageFile.getAbsolutePath());
            return config;
        }
        try {
            config = objectMapper.readValue(storageFile, PlatformBillingConfig.class);
            log.info("Loaded billing config: commissionRate={}%, llmPlanningFee={} fen",
                    config.getCommissionRate(), config.getLlmPlanningFee());
            return config;
        } catch (Exception e) {
            log.error("Failed to load billing config from {}", storageFile.getAbsolutePath(), e);
            config = new PlatformBillingConfig();
            return config;
        }
    }

    public synchronized PlatformBillingConfig get() {
        if (config == null) {
            load();
        }
        return config;
    }

    public synchronized PlatformBillingConfig save(PlatformBillingConfig updated) {
        this.config = updated;
        persist();
        log.info("Updated billing config: commissionRate={}%, llmPlanningFee={} fen",
                updated.getCommissionRate(), updated.getLlmPlanningFee());
        return config;
    }

    private void persist() {
        try {
            File parent = storageFile.getParentFile();
            if (parent != null && !parent.exists()) { parent.mkdirs(); }
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(storageFile, config);
        } catch (Exception e) {
            log.error("Failed to persist billing config to {}", storageFile.getAbsolutePath(), e);
        }
    }
}
