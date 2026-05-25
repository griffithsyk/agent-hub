package com.platform.agenthub.config;

import com.platform.agenthub.model.agent.AgentRegistration;
import com.platform.agenthub.service.agent.AgentRegistry;
import com.platform.agenthub.service.agent.SubAgent;
import org.springframework.context.annotation.Configuration;

import javax.annotation.PostConstruct;
import java.util.List;

/**
 * 在启动时将所有 SubAgent Bean 注册到 AgentRegistry。
 */
@Configuration
public class AgentConfig {

    private final AgentRegistry agentRegistry;
    private final List<SubAgent> subAgents;

    public AgentConfig(AgentRegistry agentRegistry, List<SubAgent> subAgents) {
        this.agentRegistry = agentRegistry;
        this.subAgents = subAgents;
    }

    @PostConstruct
    public void registerAgents() {
        for (SubAgent agent : subAgents) {
            AgentRegistration reg = new AgentRegistration(
                    agent.getAgentId(),
                    agent.getName(),
                    agent.getCapability(),
                    agent.getDescription(),
                    agent.getPriority(),
                    "1.0.0"
            );
            reg.setOutputKey(agent.getOutputKey());
            reg.setAgentType("BUILTIN");
            reg.setReviewStatus("APPROVED");
            reg.setRequiredCapabilities(agent.getRequiredCapabilities());
            reg.setContextKeys(agent.getContextKeys());
            agentRegistry.register(reg);
        }
    }
}
