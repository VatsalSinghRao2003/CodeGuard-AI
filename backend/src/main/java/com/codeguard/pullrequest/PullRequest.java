package com.codeguard.pullrequest;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pull_requests", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"repository_id", "pr_number"})
})
public class PullRequest {
    @Id
    private UUID id;

    @Column(name = "repository_id", nullable = false)
    private UUID repositoryId;

    @Column(name = "pr_number", nullable = false)
    private int prNumber;

    @Column(nullable = false, length = 400)
    private String title;

    private String description;

    @Column(nullable = false, length = 150)
    private String author;

    @Column(name = "source_branch", nullable = false, length = 150)
    private String sourceBranch;

    @Column(name = "target_branch", nullable = false, length = 150)
    private String targetBranch;

    @Column(name = "head_commit_sha", length = 64)
    private String headCommitSha;

    @Column(name = "base_commit_sha", length = 64)
    private String baseCommitSha;

    @Column(nullable = false, length = 30)
    private String state = "OPEN";

    @Column(name = "files_changed", nullable = false)
    private int filesChanged = 0;

    @Column(name = "lines_added", nullable = false)
    private int linesAdded = 0;

    @Column(name = "lines_deleted", nullable = false)
    private int linesDeleted = 0;

    @Column(name = "external_url", length = 500)
    private String externalUrl;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getRepositoryId() { return repositoryId; }
    public void setRepositoryId(UUID repositoryId) { this.repositoryId = repositoryId; }
    public int getPrNumber() { return prNumber; }
    public void setPrNumber(int prNumber) { this.prNumber = prNumber; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }
    public String getSourceBranch() { return sourceBranch; }
    public void setSourceBranch(String sourceBranch) { this.sourceBranch = sourceBranch; }
    public String getTargetBranch() { return targetBranch; }
    public void setTargetBranch(String targetBranch) { this.targetBranch = targetBranch; }
    public String getHeadCommitSha() { return headCommitSha; }
    public void setHeadCommitSha(String headCommitSha) { this.headCommitSha = headCommitSha; }
    public String getBaseCommitSha() { return baseCommitSha; }
    public void setBaseCommitSha(String baseCommitSha) { this.baseCommitSha = baseCommitSha; }
    public String getState() { return state; }
    public void setState(String state) { this.state = state; }
    public int getFilesChanged() { return filesChanged; }
    public void setFilesChanged(int filesChanged) { this.filesChanged = filesChanged; }
    public int getLinesAdded() { return linesAdded; }
    public void setLinesAdded(int linesAdded) { this.linesAdded = linesAdded; }
    public int getLinesDeleted() { return linesDeleted; }
    public void setLinesDeleted(int linesDeleted) { this.linesDeleted = linesDeleted; }
    public String getExternalUrl() { return externalUrl; }
    public void setExternalUrl(String externalUrl) { this.externalUrl = externalUrl; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
