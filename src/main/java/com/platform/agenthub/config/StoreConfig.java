package com.platform.agenthub.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.service.agent.AgentRegistry;
import com.platform.agenthub.store.AccountStore;
import com.platform.agenthub.store.AgentPricingStore;
import com.platform.agenthub.store.BillingTransactionStore;
import com.platform.agenthub.store.CapabilityDefinitionStore;
import com.platform.agenthub.store.ModelConfigStore;
import com.platform.agenthub.store.PromptConfigStore;
import com.platform.agenthub.store.PlatformBillingConfigStore;
import com.platform.agenthub.store.RemoteAgentStore;
import com.platform.agenthub.store.SettlementStore;
import com.platform.agenthub.store.TaskStore;
import com.platform.agenthub.store.VerificationStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StoreConfig {

    @Value("${agent.remote.storage-path:data/remote-agents.json}")
    private String remoteAgentStoragePath;

    @Value("${agent.capability.storage-path:data/capability-definitions.json}")
    private String capabilityStoragePath;

    @Value("${model-config.storage-path:data/model-configs.json}")
    private String modelConfigStoragePath;

    @Value("${billing.account.storage-path:data/accounts.json}")
    private String accountStoragePath;

    @Value("${billing.pricing.storage-path:data/agent-pricing.json}")
    private String pricingStoragePath;

    @Value("${billing.transaction.storage-path:data/billing-transactions.json}")
    private String transactionStoragePath;

    @Value("${billing.settlement.storage-path:data/settlements.json}")
    private String settlementStoragePath;

    @Value("${billing.config.storage-path:data/platform-billing-config.json}")
    private String billingConfigStoragePath;

    @Value("${agent.plan.storage-path:data/plans.json}")
    private String planStoragePath;

    @Value("${prompt-config.storage-path:data/prompt-configs.json}")
    private String promptConfigStoragePath;

    @Bean
    public VerificationStore verificationStore(ObjectMapper objectMapper) {
        return new VerificationStore(objectMapper);
    }

    @Bean
    public TaskStore taskStore(ObjectMapper objectMapper) {
        TaskStore store = new TaskStore(objectMapper, planStoragePath);
        store.load();
        return store;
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

    @Bean
    public ModelConfigStore modelConfigStore(ObjectMapper objectMapper) {
        ModelConfigStore store = new ModelConfigStore(objectMapper, modelConfigStoragePath);
        store.load();
        return store;
    }

    @Bean
    public AccountStore accountStore(ObjectMapper objectMapper) {
        AccountStore store = new AccountStore(objectMapper, accountStoragePath);
        store.load();
        return store;
    }

    @Bean
    public AgentPricingStore agentPricingStore(ObjectMapper objectMapper) {
        AgentPricingStore store = new AgentPricingStore(objectMapper, pricingStoragePath);
        store.load();
        return store;
    }

    @Bean
    public BillingTransactionStore billingTransactionStore(ObjectMapper objectMapper) {
        BillingTransactionStore store = new BillingTransactionStore(objectMapper, transactionStoragePath);
        store.load();
        return store;
    }

    @Bean
    public SettlementStore settlementStore(ObjectMapper objectMapper) {
        SettlementStore store = new SettlementStore(objectMapper, settlementStoragePath);
        store.load();
        return store;
    }

    @Bean
    public PlatformBillingConfigStore platformBillingConfigStore(ObjectMapper objectMapper) {
        PlatformBillingConfigStore store = new PlatformBillingConfigStore(objectMapper, billingConfigStoragePath);
        store.load();
        return store;
    }

    @Bean
    public PromptConfigStore promptConfigStore(ObjectMapper objectMapper) {
        PromptConfigStore store = new PromptConfigStore(objectMapper, promptConfigStoragePath);
        store.load();
        return store;
    }
}
