package com.example.moderator.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Combined database result and response object for moderation.
 * Used by camel-sql to map database rows to POJOs.
 * Also used as REST response (automatically marshaled to JSON).
 */
public class ModerationResult {

    @JsonProperty("postId")
    private String id;

    private String status;
    private String decision;
    private String reason;
    private String severity;

    @JsonProperty("similarCount")
    private Integer similarCount;

    public ModerationResult() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getDecision() {
        return decision;
    }

    public void setDecision(String decision) {
        this.decision = decision;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getSeverity() {
        return severity;
    }

    public void setSeverity(String severity) {
        this.severity = severity;
    }

    public Integer getSimilarCount() {
        return similarCount;
    }

    public void setSimilarCount(Integer similarCount) {
        this.similarCount = similarCount;
    }

    @Override
    public String toString() {
        return "ModerationResult{" +
                "id='" + id + '\'' +
                ", status='" + status + '\'' +
                ", decision='" + decision + '\'' +
                ", reason='" + reason + '\'' +
                ", severity='" + severity + '\'' +
                ", similarCount=" + similarCount +
                '}';
    }
}
