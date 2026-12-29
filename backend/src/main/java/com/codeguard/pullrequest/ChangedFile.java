package com.codeguard.pullrequest;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "changed_files")
public class ChangedFile {
    @Id
    private UUID id;

    @Column(name = "pull_request_id", nullable = false)
    private UUID pullRequestId;

    @Column(name = "file_path", nullable = false, length = 600)
    private String filePath;

    @Column(name = "change_type", nullable = false, length = 30)
    private String changeType;

    @Column(name = "lines_added", nullable = false)
    private int linesAdded = 0;

    @Column(name = "lines_deleted", nullable = false)
    private int linesDeleted = 0;

    @Column(name = "patch_content")
    private String patchContent;

    @Column(length = 50)
    private String language;

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getPullRequestId() { return pullRequestId; }
    public void setPullRequestId(UUID pullRequestId) { this.pullRequestId = pullRequestId; }
    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }
    public String getChangeType() { return changeType; }
    public void setChangeType(String changeType) { this.changeType = changeType; }
    public int getLinesAdded() { return linesAdded; }
    public void setLinesAdded(int linesAdded) { this.linesAdded = linesAdded; }
    public int getLinesDeleted() { return linesDeleted; }
    public void setLinesDeleted(int linesDeleted) { this.linesDeleted = linesDeleted; }
    public String getPatchContent() { return patchContent; }
    public void setPatchContent(String patchContent) { this.patchContent = patchContent; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
}
