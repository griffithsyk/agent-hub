package com.platform.agenthub.model.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

/**
 * Dapr CloudEvent 包裹 — Dapr 投递消息时使用 CloudEvent 格式，
 * 原始 payload 在 data 字段中。
 */
public class CloudEvent {

    @JsonProperty("id")
    private String id;

    @JsonProperty("source")
    private String source;

    @JsonProperty("type")
    private String type;

    @JsonProperty("specversion")
    private String specversion;

    @JsonProperty("datacontenttype")
    private String datacontenttype;

    @JsonProperty("data")
    private Map<String, Object> data;

    @JsonProperty("pubsubname")
    private String pubsubname;

    @JsonProperty("topic")
    private String topic;

    public CloudEvent() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getSpecversion() { return specversion; }
    public void setSpecversion(String specversion) { this.specversion = specversion; }
    public String getDatacontenttype() { return datacontenttype; }
    public void setDatacontenttype(String datacontenttype) { this.datacontenttype = datacontenttype; }
    public Map<String, Object> getData() { return data; }
    public void setData(Map<String, Object> data) { this.data = data; }
    public String getPubsubname() { return pubsubname; }
    public void setPubsubname(String pubsubname) { this.pubsubname = pubsubname; }
    public String getTopic() { return topic; }
    public void setTopic(String topic) { this.topic = topic; }
}
