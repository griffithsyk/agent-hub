package com.platform.agenthub.model.agent;

import com.fasterxml.jackson.annotation.JsonProperty;

public class ModelConfig {

    @JsonProperty("id")
    private String id;

    @JsonProperty("name")
    private String name;

    @JsonProperty("provider")
    private String provider;

    @JsonProperty("api_url")
    private String apiUrl;

    @JsonProperty("api_key")
    private String apiKey;

    @JsonProperty("model_name")
    private String modelName;

    @JsonProperty("temperature")
    private double temperature = 0.3;

    @JsonProperty("is_default")
    private boolean isDefault = false;

    @JsonProperty("created_at")
    private String createdAt;

    @JsonProperty("updated_at")
    private String updatedAt;

    public ModelConfig() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getApiUrl() { return apiUrl; }
    public void setApiUrl(String apiUrl) { this.apiUrl = apiUrl; }
    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }
    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }
    public double getTemperature() { return temperature; }
    public void setTemperature(double temperature) { this.temperature = temperature; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
    @JsonProperty("is_default")
    public boolean isDefault() { return isDefault; }
    @JsonProperty("is_default")
    public void setDefault(boolean aDefault) { isDefault = aDefault; }
}
