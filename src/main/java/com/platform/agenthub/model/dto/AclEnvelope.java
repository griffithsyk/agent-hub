package com.platform.agenthub.model.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

public class AclEnvelope {

    @JsonProperty("envelope_id")
    private final String envelopeId;

    @JsonProperty("dapr_topic")
    private final String daprTopic;

    @JsonProperty("session_id")
    private final String sessionId;

    @JsonProperty("performative")
    private final String performative;

    @JsonProperty("ontology")
    private final String ontology;

    @JsonProperty("payload")
    private final Map<String, Object> payload;

    public AclEnvelope(@JsonProperty("envelope_id") String envelopeId,
                       @JsonProperty("dapr_topic") String daprTopic,
                       @JsonProperty("session_id") String sessionId,
                       @JsonProperty("performative") String performative,
                       @JsonProperty("ontology") String ontology,
                       @JsonProperty("payload") Map<String, Object> payload) {
        this.envelopeId = envelopeId;
        this.daprTopic = daprTopic;
        this.sessionId = sessionId;
        this.performative = performative;
        this.ontology = ontology;
        this.payload = payload;
    }

    public String getEnvelopeId() { return envelopeId; }
    public String getDaprTopic() { return daprTopic; }
    public String getSessionId() { return sessionId; }
    public String getPerformative() { return performative; }
    public String getOntology() { return ontology; }
    public Map<String, Object> getPayload() { return payload; }
}
