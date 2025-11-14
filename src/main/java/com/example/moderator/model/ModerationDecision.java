package com.example.moderator.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Represents the structured output from the AI moderator.
 * This POJO is used with structured output conversion to ensure
 * the AI returns decisions in a consistent format.
 */
public class ModerationDecision {

    @JsonProperty("decision")
    private String decision; // APPROVED, REJECTED, PENDING_REVIEW

    @JsonProperty("reason")
    private String reason;

    @JsonProperty("severity")
    private String severity; // SPAM, HATE, INAPPROPRIATE (null for approved)

    @JsonProperty("confidence")
    private Double confidence; // 0.0 to 1.0

    public ModerationDecision() {
    }

    public ModerationDecision(String decision, String reason) {
        this.decision = decision;
        this.reason = reason;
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

    public Double getConfidence() {
        return confidence;
    }

    public void setConfidence(Double confidence) {
        this.confidence = confidence;
    }

    @Override
    public String toString() {
        return "ModerationDecision{" +
                "decision='" + decision + '\'' +
                ", reason='" + reason + '\'' +
                ", severity='" + severity + '\'' +
                ", confidence=" + confidence +
                '}';
    }
}
