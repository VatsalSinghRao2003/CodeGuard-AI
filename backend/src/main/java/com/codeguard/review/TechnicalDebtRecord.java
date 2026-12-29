package com.codeguard.review;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "technical_debt_records")
public class TechnicalDebtRecord {
    @Id
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "repository_id", nullable = false)
    private UUID repositoryId;

    @Column(name = "review_id")
    private UUID reviewId;

    @Column(name = "module_name", nullable = false)
    private String moduleName;

    @Column(name = "complexity_score", nullable = false)
    private int complexityScore;

    @Column(name = "duplication_count", nullable = false)
    private int duplicationCount;

    @Column(name = "maintainability_idx", nullable = false)
    private double maintainabilityIdx = 100.0;

    @Column(name = "issue_count", nullable = false)
    private int issueCount;

    @Column(name = "estimated_hours", nullable = false)
    private double estimatedHours;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
        if (recordedAt == null) recordedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }
    public UUID getRepositoryId() { return repositoryId; }
    public void setRepositoryId(UUID repositoryId) { this.repositoryId = repositoryId; }
    public UUID getReviewId() { return reviewId; }
    public void setReviewId(UUID reviewId) { this.reviewId = reviewId; }
    public String getModuleName() { return moduleName; }
    public void setModuleName(String moduleName) { this.moduleName = moduleName; }
    public int getComplexityScore() { return complexityScore; }
    public void setComplexityScore(int complexityScore) { this.complexityScore = complexityScore; }
    public int getDuplicationCount() { return duplicationCount; }
    public void setDuplicationCount(int duplicationCount) { this.duplicationCount = duplicationCount; }
    public double getMaintainabilityIdx() { return maintainabilityIdx; }
    public void setMaintainabilityIdx(double maintainabilityIdx) { this.maintainabilityIdx = maintainabilityIdx; }
    public int getIssueCount() { return issueCount; }
    public void setIssueCount(int issueCount) { this.issueCount = issueCount; }
    public double getEstimatedHours() { return estimatedHours; }
    public void setEstimatedHours(double estimatedHours) { this.estimatedHours = estimatedHours; }
    public Instant getRecordedAt() { return recordedAt; }
}
