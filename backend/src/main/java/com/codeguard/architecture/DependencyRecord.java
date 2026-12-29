package com.codeguard.architecture;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "dependency_records")
public class DependencyRecord {

    @Id
    private UUID id;

    @Column(name = "repository_id", nullable = false)
    private UUID repositoryId;

    @Column(name = "review_id")
    private UUID reviewId;

    @Column(name = "source_module", nullable = false, length = 300)
    private String sourceModule;

    @Column(name = "target_module", nullable = false, length = 300)
    private String targetModule;

    @Column(name = "dependency_type", nullable = false, length = 50)
    private String dependencyType;

    @Column(name = "is_circular", nullable = false)
    private boolean isCircular;

    @Column(name = "is_violation", nullable = false)
    private boolean isViolation;

    @Column(name = "violation_note", length = 500)
    private String violationNote;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public DependencyRecord() {}

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
        if (createdAt == null) createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getRepositoryId() { return repositoryId; }
    public void setRepositoryId(UUID repositoryId) { this.repositoryId = repositoryId; }

    public UUID getReviewId() { return reviewId; }
    public void setReviewId(UUID reviewId) { this.reviewId = reviewId; }

    public String getSourceModule() { return sourceModule; }
    public void setSourceModule(String sourceModule) { this.sourceModule = sourceModule; }

    public String getTargetModule() { return targetModule; }
    public void setTargetModule(String targetModule) { this.targetModule = targetModule; }

    public String getDependencyType() { return dependencyType; }
    public void setDependencyType(String dependencyType) { this.dependencyType = dependencyType; }

    public boolean isCircular() { return isCircular; }
    public void setCircular(boolean circular) { isCircular = circular; }

    public boolean isViolation() { return isViolation; }
    public void setViolation(boolean violation) { isViolation = violation; }

    public String getViolationNote() { return violationNote; }
    public void setViolationNote(String violationNote) { this.violationNote = violationNote; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
