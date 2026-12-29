package com.codeguard.review;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "review_file_snapshots")
public class ReviewFileSnapshot {
    @Id
    private UUID id;

    @Column(name = "review_id", nullable = false)
    private UUID reviewId;

    @Column(name = "file_path", nullable = false)
    private String filePath;

    private String language;

    @Column(name = "line_count", nullable = false)
    private int lineCount;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
    }

    public UUID getId() { return id; }
    public UUID getReviewId() { return reviewId; }
    public void setReviewId(UUID reviewId) { this.reviewId = reviewId; }
    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public int getLineCount() { return lineCount; }
    public void setLineCount(int lineCount) { this.lineCount = lineCount; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
}
