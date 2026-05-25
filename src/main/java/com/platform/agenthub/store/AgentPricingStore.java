package com.platform.agenthub.store;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.billing.AgentPricing;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class AgentPricingStore {

    private static final Logger log = LoggerFactory.getLogger(AgentPricingStore.class);

    private final ObjectMapper objectMapper;
    private final File storageFile;
    private final List<AgentPricing> pricingList = new ArrayList<>();

    public AgentPricingStore(ObjectMapper objectMapper, String storagePath) {
        this.objectMapper = objectMapper;
        this.storageFile = new File(storagePath);
    }

    public synchronized void load() {
        if (!storageFile.exists()) {
            log.info("No agent pricing file at {}, starting empty", storageFile.getAbsolutePath());
            return;
        }
        try {
            List<AgentPricing> loaded = objectMapper.readValue(
                    storageFile, new TypeReference<List<AgentPricing>>() {});
            pricingList.clear();
            pricingList.addAll(loaded);
            log.info("Loaded {} pricing records from {}", loaded.size(), storageFile.getAbsolutePath());
        } catch (Exception e) {
            log.error("Failed to load agent pricing from {}", storageFile.getAbsolutePath(), e);
        }
    }

    public synchronized void add(AgentPricing pricing) {
        pricingList.add(pricing);
        persist();
        log.info("Added pricing: id={}, agent={}, price={} fen",
                pricing.getPricingId(), pricing.getAgentId(), pricing.getPerCallPrice());
    }

    public synchronized AgentPricing findActiveByAgentId(String agentId) {
        for (AgentPricing pricing : pricingList) {
            if (pricing.getAgentId().equals(agentId) && pricing.getEffectiveTo() == null) {
                return pricing;
            }
        }
        return null;
    }

    public synchronized List<AgentPricing> findByMerchantAccountId(String merchantAccountId) {
        List<AgentPricing> result = new ArrayList<>();
        for (AgentPricing pricing : pricingList) {
            if (merchantAccountId.equals(pricing.getMerchantAccountId())) result.add(pricing);
        }
        return Collections.unmodifiableList(result);
    }

    public synchronized List<AgentPricing> getAll() {
        return Collections.unmodifiableList(new ArrayList<>(pricingList));
    }

    private void persist() {
        try {
            File parent = storageFile.getParentFile();
            if (parent != null && !parent.exists()) { parent.mkdirs(); }
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(storageFile, pricingList);
        } catch (Exception e) {
            log.error("Failed to persist agent pricing to {}", storageFile.getAbsolutePath(), e);
        }
    }
}
