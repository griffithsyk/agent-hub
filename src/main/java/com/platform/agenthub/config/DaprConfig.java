package com.platform.agenthub.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

@Configuration
public class DaprConfig {

    @Value("${agent.remote.http-timeout-seconds:30}")
    private int remoteHttpTimeoutSeconds;

    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }

    @Bean
    @Qualifier("remoteAgentRestTemplate")
    public RestTemplate remoteAgentRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(remoteHttpTimeoutSeconds * 1000);
        return new RestTemplate(factory);
    }
}
