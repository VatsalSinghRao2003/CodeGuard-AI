package com.codeguard.settings;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "workspace_settings")
public class WorkspaceSettings {
    @Id
    private UUID id;

    @Column(name = "organization_id", nullable = false, unique = true)
    private UUID organizationId;

    @Column(name = "ai_provider", nullable = false, length = 40)
    private String aiProvider = "none";

    @Column(name = "ai_model", length = 120)
    private String aiModel;

    @Column(name = "ai_local_only", nullable = false)
    private boolean aiLocalOnly = true;

    @Column(name = "notify_on_critical", nullable = false)
    private boolean notifyOnCritical = true;

    @Column(name = "notify_on_review_done", nullable = false)
    private boolean notifyOnReviewDone = true;

    @Column(name = "auto_scan_pr", nullable = false)
    private boolean autoScanPr = false;

    @Column(name = "max_files_per_scan", nullable = false)
    private int maxFilesPerScan = 500;

    @Column(name = "excluded_paths", length = 1000)
    private String excludedPaths = "node_modules,dist,target,build,.git,coverage";

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
        updatedAt = Instant.now();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }
    public String getAiProvider() { return aiProvider; }
    public void setAiProvider(String aiProvider) { this.aiProvider = aiProvider; }
    public String getAiModel() { return aiModel; }
    public void setAiModel(String aiModel) { this.aiModel = aiModel; }
    public boolean isAiLocalOnly() { return aiLocalOnly; }
    public void setAiLocalOnly(boolean aiLocalOnly) { this.aiLocalOnly = aiLocalOnly; }
    public boolean isNotifyOnCritical() { return notifyOnCritical; }
    public void setNotifyOnCritical(boolean notifyOnCritical) { this.notifyOnCritical = notifyOnCritical; }
    public boolean isNotifyOnReviewDone() { return notifyOnReviewDone; }
    public void setNotifyOnReviewDone(boolean notifyOnReviewDone) { this.notifyOnReviewDone = notifyOnReviewDone; }
    public boolean isAutoScanPr() { return autoScanPr; }
    public void setAutoScanPr(boolean autoScanPr) { this.autoScanPr = autoScanPr; }
    public int getMaxFilesPerScan() { return maxFilesPerScan; }
    public void setMaxFilesPerScan(int maxFilesPerScan) { this.maxFilesPerScan = maxFilesPerScan; }
    public String getExcludedPaths() { return excludedPaths; }
    public void setExcludedPaths(String excludedPaths) { this.excludedPaths = excludedPaths; }
    public Instant getUpdatedAt() { return updatedAt; }
}
