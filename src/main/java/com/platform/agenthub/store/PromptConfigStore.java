package com.platform.agenthub.store;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.agent.PromptConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PromptConfigStore {

    private static final Logger log = LoggerFactory.getLogger(PromptConfigStore.class);

    private final ObjectMapper objectMapper;
    private final File storageFile;
    private final List<PromptConfig> configs = new ArrayList<>();

    public PromptConfigStore(ObjectMapper objectMapper, String storagePath) {
        this.objectMapper = objectMapper;
        this.storageFile = new File(storagePath);
    }

    public synchronized void load() {
        if (!storageFile.exists()) {
            log.info("No prompt configs file at {}, starting empty", storageFile.getAbsolutePath());
            return;
        }
        try {
            List<PromptConfig> loaded = objectMapper.readValue(
                    storageFile, new TypeReference<List<PromptConfig>>() {});
            configs.clear();
            configs.addAll(loaded);
            log.info("Loaded {} prompt configs from {}", loaded.size(), storageFile.getAbsolutePath());
        } catch (Exception e) {
            log.error("Failed to load prompt configs from {}", storageFile.getAbsolutePath(), e);
        }
    }

    public synchronized void add(PromptConfig config) {
        configs.add(config);
        persist();
        log.info("Added prompt config: id={}, name={}", config.getId(), config.getName());
    }

    public synchronized PromptConfig update(String id, PromptConfig updated) {
        for (int i = 0; i < configs.size(); i++) {
            if (configs.get(i).getId().equals(id)) {
                configs.set(i, updated);
                persist();
                return updated;
            }
        }
        return null;
    }

    public synchronized PromptConfig remove(String id) {
        for (int i = 0; i < configs.size(); i++) {
            if (configs.get(i).getId().equals(id)) {
                PromptConfig removed = configs.remove(i);
                persist();
                return removed;
            }
        }
        return null;
    }

    public synchronized List<PromptConfig> getAll() {
        return Collections.unmodifiableList(new ArrayList<>(configs));
    }

    public synchronized PromptConfig findById(String id) {
        for (PromptConfig config : configs) {
            if (config.getId().equals(id)) return config;
        }
        return null;
    }

    public synchronized PromptConfig findDefault() {
        for (PromptConfig config : configs) {
            if (config.isDefault()) return config;
        }
        return null;
    }

    private void persist() {
        try {
            File parent = storageFile.getParentFile();
            if (parent != null && !parent.exists()) { parent.mkdirs(); }
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(storageFile, configs);
        } catch (Exception e) {
            log.error("Failed to persist prompt configs to {}", storageFile.getAbsolutePath(), e);
        }
    }
}
