package com.platform.agenthub.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.dto.AclEnvelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

/**
 * 通过 Dapr HTTP API 发布消息到 Pub/Sub 总线。
 */
@Service
public class DaprPublisherService {

    private static final Logger log = LoggerFactory.getLogger(DaprPublisherService.class);

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${dapr.pubsub.name:pubsub}")
    private String pubsubName;

    @Value("${dapr.pubsub.topic.result:trade.document.verification.result}")
    private String resultTopic;

    @Value("${dapr.pubsub.topic.dispatch:agent.task.dispatch}")
    private String dispatchTopic;

    @Value("${dapr.pubsub.topic.agent-result:agent.task.result}")
    private String agentResultTopic;

    @Value("${dapr.http.port:3501}")
    private int daprHttpPort;

    @Value("${dapr.http.host:localhost}")
    private String daprHttpHost;

    public DaprPublisherService(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    public void publishVerificationResult(AclEnvelope resultEnvelope) {
        publishToTopic(resultTopic, resultEnvelope);
    }

    public void publishTaskDispatch(AclEnvelope dispatchEnvelope) {
        publishToTopic(dispatchTopic, dispatchEnvelope);
    }

    public void publishTaskResult(AclEnvelope resultEnvelope) {
        publishToTopic(agentResultTopic, resultEnvelope);
    }

    public void publishToTopic(String topic, AclEnvelope envelope) {
        try {
            String json = objectMapper.writeValueAsString(envelope);
            String url = String.format("http://%s:%d/v1.0/publish/%s/%s",
                    daprHttpHost, daprHttpPort, pubsubName, topic);

            log.info("发布消息到 topic={}, envelopeId={}", topic, envelope.getEnvelopeId());

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<String> entity = new HttpEntity<>(json, headers);

            restTemplate.exchange(url, HttpMethod.POST, entity, String.class);

            log.info("消息发布成功 topic={}, envelopeId={}", topic, envelope.getEnvelopeId());
        } catch (Exception e) {
            log.error("消息发布失败 topic={}, envelopeId={}", topic, envelope.getEnvelopeId(), e);
            throw new PublishException("发布消息到 Dapr 失败: topic=" + topic, e);
        }
    }

    public static class PublishException extends RuntimeException {
        public PublishException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
