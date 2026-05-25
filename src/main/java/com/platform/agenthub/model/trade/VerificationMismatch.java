package com.platform.agenthub.model.trade;

import com.fasterxml.jackson.annotation.JsonProperty;

public class VerificationMismatch {

    @JsonProperty("rule")
    private final String rule;
    @JsonProperty("field")
    private final String field;
    @JsonProperty("expected")
    private final String expected;
    @JsonProperty("actual")
    private final String actual;
    @JsonProperty("severity")
    private final String severity;
    @JsonProperty("description")
    private final String description;

    public VerificationMismatch(@JsonProperty("rule") String rule,
                                @JsonProperty("field") String field,
                                @JsonProperty("expected") String expected,
                                @JsonProperty("actual") String actual,
                                @JsonProperty("severity") String severity,
                                @JsonProperty("description") String description) {
        this.rule = rule;
        this.field = field;
        this.expected = expected;
        this.actual = actual;
        this.severity = severity;
        this.description = description;
    }

    public String getRule() { return rule; }
    public String getField() { return field; }
    public String getExpected() { return expected; }
    public String getActual() { return actual; }
    public String getSeverity() { return severity; }
    public String getDescription() { return description; }
}
