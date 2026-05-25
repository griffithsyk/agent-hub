package com.platform.agenthub.store;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.agent.CapabilityDefinition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.*;
import java.util.stream.Collectors;

public class CapabilityDefinitionStore {

    private static final Logger log = LoggerFactory.getLogger(CapabilityDefinitionStore.class);

    private final ObjectMapper objectMapper;
    private final File storageFile;
    private final List<CapabilityDefinition> definitions = new ArrayList<>();

    public CapabilityDefinitionStore(ObjectMapper objectMapper, String storagePath) {
        this.objectMapper = objectMapper;
        this.storageFile = new File(storagePath);
    }

    public synchronized void load() {
        if (!storageFile.exists()) {
            log.info("No capability definitions file at {}, starting empty", storageFile.getAbsolutePath());
            return;
        }
        try {
            List<CapabilityDefinition> loaded = objectMapper.readValue(
                    storageFile, new TypeReference<List<CapabilityDefinition>>() {});
            definitions.clear();
            definitions.addAll(loaded);
            log.info("Loaded {} capability definitions from {}", loaded.size(), storageFile.getAbsolutePath());
        } catch (Exception e) {
            log.error("Failed to load capability definitions", e);
        }
    }

    public synchronized void add(CapabilityDefinition def) {
        definitions.add(def);
        persist();
        log.info("Added capability definition: code={}, name={}", def.getCode(), def.getName());
    }

    public synchronized CapabilityDefinition update(String code, CapabilityDefinition updated) {
        for (int i = 0; i < definitions.size(); i++) {
            if (definitions.get(i).getCode().equals(code)) {
                definitions.set(i, updated);
                persist();
                return updated;
            }
        }
        return null;
    }

    public synchronized CapabilityDefinition remove(String code) {
        for (int i = 0; i < definitions.size(); i++) {
            if (definitions.get(i).getCode().equals(code)) {
                CapabilityDefinition removed = definitions.remove(i);
                persist();
                return removed;
            }
        }
        return null;
    }

    public synchronized List<CapabilityDefinition> getAll() {
        return Collections.unmodifiableList(new ArrayList<>(definitions));
    }

    public synchronized List<CapabilityDefinition> findPublished() {
        return definitions.stream().filter(CapabilityDefinition::isPublished)
                .collect(Collectors.toList());
    }

    public synchronized CapabilityDefinition findByCode(String code) {
        for (CapabilityDefinition def : definitions) {
            if (def.getCode().equals(code)) return def;
        }
        return null;
    }

    private void persist() {
        try {
            File parent = storageFile.getParentFile();
            if (parent != null && !parent.exists()) { parent.mkdirs(); }
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(storageFile, definitions);
        } catch (Exception e) {
            log.error("Failed to persist capability definitions", e);
        }
    }
}
