package com.platform.agenthub.store;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.agent.AgentRegistration;
import com.platform.agenthub.service.agent.AgentRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class RemoteAgentStore {

    private static final Logger log = LoggerFactory.getLogger(RemoteAgentStore.class);

    private final ObjectMapper objectMapper;
    private final File storageFile;
    private final AgentRegistry agentRegistry;
    private final List<AgentRegistration> remoteAgents = new ArrayList<>();

    public RemoteAgentStore(ObjectMapper objectMapper, String storagePath, AgentRegistry agentRegistry) {
        this.objectMapper = objectMapper;
        this.storageFile = new File(storagePath);
        this.agentRegistry = agentRegistry;
    }

    public synchronized void load() {
        if (!storageFile.exists()) {
            log.info("No remote agent file found at {}, starting empty", storageFile.getAbsolutePath());
            return;
        }
        try {
            List<AgentRegistration> loaded = objectMapper.readValue(
                    storageFile, new TypeReference<List<AgentRegistration>>() {});
            for (AgentRegistration reg : loaded) {
                reg.setStatus("UNKNOWN");
                remoteAgents.add(reg);
                agentRegistry.register(reg);
                log.info("Loaded remote agent: id={}, capability={}, callback={}",
                        reg.getAgentId(), reg.getCapability(), reg.getCallbackUrl());
            }
            log.info("Loaded {} remote agents from {}", loaded.size(), storageFile.getAbsolutePath());
        } catch (Exception e) {
            log.error("Failed to load remote agents from {}", storageFile.getAbsolutePath(), e);
        }
    }

    public synchronized void add(AgentRegistration registration) {
        remoteAgents.add(registration);
        agentRegistry.register(registration);
        persist();
        log.info("Registered remote agent: id={}, capability={}", registration.getAgentId(), registration.getCapability());
    }

    public synchronized AgentRegistration remove(String agentId) {
        for (int i = 0; i < remoteAgents.size(); i++) {
            if (remoteAgents.get(i).getAgentId().equals(agentId)) {
                AgentRegistration removed = remoteAgents.remove(i);
                persist();
                return removed;
            }
        }
        return null;
    }

    public synchronized List<AgentRegistration> getAll() {
        return Collections.unmodifiableList(new ArrayList<>(remoteAgents));
    }

    public synchronized AgentRegistration findByAgentId(String agentId) {
        for (AgentRegistration reg : remoteAgents) {
            if (reg.getAgentId().equals(agentId)) {
                return reg;
            }
        }
        return null;
    }

    public synchronized void persistSync() {
        persist();
    }

    private void persist() {
        try {
            File parent = storageFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(storageFile, remoteAgents);
        } catch (Exception e) {
            log.error("Failed to persist remote agents to {}", storageFile.getAbsolutePath(), e);
        }
    }
}
