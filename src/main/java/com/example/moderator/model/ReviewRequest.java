package com.example.moderator.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Represents a moderation review request for human moderators.
 * Used for displaying pending reviews via REST API and submitting decisions.
 */
public class ReviewRequest {

    @JsonProperty("postId")
    private String postId;

    @JsonProperty("content")
    private String content;

    @JsonProperty("reason")
    private String reason;

    @JsonProperty("similarCount")
    private Integer similarCount;

    @JsonProperty("timestamp")
    private String timestamp;

    @JsonProperty("aiAnalysis")
    private String aiAnalysis;

    // Fields for human decision (when returning decision)
    @JsonProperty("decision")
    private String decision; // APPROVED or REJECTED

    @JsonProperty("moderatorId")
    private String moderatorId;

    @JsonProperty("notes")
    private String notes;

    public ReviewRequest() {
    }

    public String getPostId() {
        return postId;
    }

    public void setPostId(String postId) {
        this.postId = postId;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public Integer getSimilarCount() {
        return similarCount;
    }

    public void setSimilarCount(Integer similarCount) {
        this.similarCount = similarCount;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(String timestamp) {
        this.timestamp = timestamp;
    }

    public String getAiAnalysis() {
        return aiAnalysis;
    }

    public void setAiAnalysis(String aiAnalysis) {
        this.aiAnalysis = aiAnalysis;
    }

    public String getDecision() {
        return decision;
    }

    public void setDecision(String decision) {
        this.decision = decision;
    }

    public String getModeratorId() {
        return moderatorId;
    }

    public void setModeratorId(String moderatorId) {
        this.moderatorId = moderatorId;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    @Override
    public String toString() {
        return "ReviewRequest{" +
                "postId='" + postId + '\'' +
                ", content='" + content + '\'' +
                ", reason='" + reason + '\'' +
                ", similarCount=" + similarCount +
                ", decision='" + decision + '\'' +
                ", moderatorId='" + moderatorId + '\'' +
                '}';
    }
}
