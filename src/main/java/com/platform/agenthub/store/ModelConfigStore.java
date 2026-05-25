package com.platform.agenthub.store;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.agent.ModelConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ModelConfigStore {

    private static final Logger log = LoggerFactory.getLogger(ModelConfigStore.class);

    private final ObjectMapper objectMapper;
    private final File storageFile;
    private final List<ModelConfig> configs = new ArrayList<>();

    public ModelConfigStore(ObjectMapper objectMapper, String storagePath) {
        this.objectMapper = objectMapper;
        this.storageFile = new File(storagePath);
    }

    public synchronized void load() {
        if (!storageFile.exists()) {
            log.info("No model configs file at {}, starting empty", storageFile.getAbsolutePath());
            return;
        }
        try {
            List<ModelConfig> loaded = objectMapper.readValue(
                    storageFile, new TypeReference<List<ModelConfig>>() {});
            configs.clear();
            configs.addAll(loaded);
            log.info("Loaded {} model configs from {}", loaded.size(), storageFile.getAbsolutePath());
        } catch (Exception e) {
            log.error("Failed to load model configs from {}", storageFile.getAbsolutePath(), e);
        }
    }

    public synchronized void add(ModelConfig config) {
        configs.add(config);
        persist();
        log.info("Added model config: id={}, name={}", config.getId(), config.getName());
    }

    public synchronized ModelConfig update(String id, ModelConfig updated) {
        for (int i = 0; i < configs.size(); i++) {
            if (configs.get(i).getId().equals(id)) {
                configs.set(i, updated);
                persist();
                return updated;
            }
        }
        return null;
    }

    public synchronized ModelConfig remove(String id) {
        for (int i = 0; i < configs.size(); i++) {
            if (configs.get(i).getId().equals(id)) {
                ModelConfig removed = configs.remove(i);
                persist();
                return removed;
            }
        }
        return null;
    }

    public synchronized List<ModelConfig> getAll() {
        return Collections.unmodifiableList(new ArrayList<>(configs));
    }

    public synchronized ModelConfig findById(String id) {
        for (ModelConfig config : configs) {
            if (config.getId().equals(id)) return config;
        }
        return null;
    }

    public synchronized ModelConfig findDefault() {
        for (ModelConfig config : configs) {
            if (config.isDefault()) return config;
        }
        return configs.isEmpty() ? null : configs.get(0);
    }

    public synchronized void setDefault(String id) {
        for (ModelConfig config : configs) {
            config.setDefault(config.getId().equals(id));
        }
        persist();
        log.info("Set default model config: id={}", id);
    }

    private void persist() {
        try {
            File parent = storageFile.getParentFile();
            if (parent != null && !parent.exists()) { parent.mkdirs(); }
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(storageFile, configs);
        } catch (Exception e) {
            log.error("Failed to persist model configs to {}", storageFile.getAbsolutePath(), e);
        }
    }
}
