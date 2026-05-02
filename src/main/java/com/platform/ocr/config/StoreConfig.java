package com.platform.ocr.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.ocr.service.agent.AgentRegistry;
import com.platform.ocr.store.CapabilityDefinitionStore;
import com.platform.ocr.store.RemoteAgentStore;
import com.platform.ocr.store.TaskStore;
import com.platform.ocr.store.VerificationStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StoreConfig {

    @Value("${agent.remote.storage-path:data/remote-agents.json}")
    private String remoteAgentStoragePath;

    @Value("${agent.capability.storage-path:data/capability-definitions.json}")
    private String capabilityStoragePath;

    @Bean
    public VerificationStore verificationStore(ObjectMapper objectMapper) {
        return new VerificationStore(objectMapper);
    }

    @Bean
    public TaskStore taskStore(ObjectMapper objectMapper) {
        return new TaskStore(objectMapper);
    }

    @Bean
    public RemoteAgentStore remoteAgentStore(ObjectMapper objectMapper, AgentRegistry agentRegistry) {
        RemoteAgentStore store = new RemoteAgentStore(objectMapper, remoteAgentStoragePath, agentRegistry);
        store.load();
        return store;
    }

    @Bean
    public CapabilityDefinitionStore capabilityDefinitionStore(ObjectMapper objectMapper) {
        CapabilityDefinitionStore store = new CapabilityDefinitionStore(objectMapper, capabilityStoragePath);
        store.load();
        return store;
    }
}
