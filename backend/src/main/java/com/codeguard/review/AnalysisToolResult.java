package com.codeguard.review;

import com.codeguard.common.Enums.ToolStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "analysis_tool_results")
public class AnalysisToolResult {
    @Id
    private UUID id;

    @Column(name = "review_id", nullable = false)
    private UUID reviewId;

    @Column(name = "tool_name", nullable = false)
    private String toolName;

    private String language;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ToolStatus status;

    @Column(name = "findings_count", nullable = false)
    private int findingsCount;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "version_info")
    private String versionInfo;

    @Column(columnDefinition = "TEXT")
    private String details;

    @Column(name = "executed_at", nullable = false)
    private Instant executedAt;

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
        if (executedAt == null) executedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getReviewId() { return reviewId; }
    public void setReviewId(UUID reviewId) { this.reviewId = reviewId; }
    public String getToolName() { return toolName; }
    public void setToolName(String toolName) { this.toolName = toolName; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public ToolStatus getStatus() { return status; }
    public void setStatus(ToolStatus status) { this.status = status; }
    public int getFindingsCount() { return findingsCount; }
    public void setFindingsCount(int findingsCount) { this.findingsCount = findingsCount; }
    public Long getDurationMs() { return durationMs; }
    public void setDurationMs(Long durationMs) { this.durationMs = durationMs; }
    public String getVersionInfo() { return versionInfo; }
    public void setVersionInfo(String versionInfo) { this.versionInfo = versionInfo; }
    public String getDetails() { return details; }
    public void setDetails(String details) { this.details = details; }
    public Instant getExecutedAt() { return executedAt; }
}
