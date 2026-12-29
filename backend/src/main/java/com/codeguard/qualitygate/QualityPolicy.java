package com.codeguard.qualitygate;

import com.codeguard.common.Enums.QualityGateDecision;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "quality_policies")
public class QualityPolicy {
    @Id
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false)
    private int version = 1;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "max_critical_findings", nullable = false)
    private int maxCriticalFindings = 0;

    @Column(name = "max_high_findings", nullable = false)
    private int maxHighFindings = 3;

    @Column(name = "max_medium_findings", nullable = false)
    private int maxMediumFindings = 25;

    @Column(name = "block_on_secrets", nullable = false)
    private boolean blockOnSecrets = true;

    @Column(name = "block_on_breaking_api", nullable = false)
    private boolean blockOnBreakingApi = true;

    @Column(name = "allow_ai_only_blocking", nullable = false)
    private boolean allowAiOnlyBlocking = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "critical_action", nullable = false, length = 40)
    private QualityGateDecision criticalAction = QualityGateDecision.BLOCK;

    @Enumerated(EnumType.STRING)
    @Column(name = "high_action", nullable = false, length = 40)
    private QualityGateDecision highAction = QualityGateDecision.REQUIRE_HUMAN_APPROVAL;

    @Enumerated(EnumType.STRING)
    @Column(name = "medium_action", nullable = false, length = 40)
    private QualityGateDecision mediumAction = QualityGateDecision.WARN;

    @Enumerated(EnumType.STRING)
    @Column(name = "low_action", nullable = false, length = 40)
    private QualityGateDecision lowAction = QualityGateDecision.PASS;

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
    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public int getMaxCriticalFindings() { return maxCriticalFindings; }
    public void setMaxCriticalFindings(int maxCriticalFindings) { this.maxCriticalFindings = maxCriticalFindings; }
    public int getMaxHighFindings() { return maxHighFindings; }
    public void setMaxHighFindings(int maxHighFindings) { this.maxHighFindings = maxHighFindings; }
    public int getMaxMediumFindings() { return maxMediumFindings; }
    public void setMaxMediumFindings(int maxMediumFindings) { this.maxMediumFindings = maxMediumFindings; }
    public boolean isBlockOnSecrets() { return blockOnSecrets; }
    public void setBlockOnSecrets(boolean blockOnSecrets) { this.blockOnSecrets = blockOnSecrets; }
    public boolean isBlockOnBreakingApi() { return blockOnBreakingApi; }
    public void setBlockOnBreakingApi(boolean blockOnBreakingApi) { this.blockOnBreakingApi = blockOnBreakingApi; }
    public boolean isAllowAiOnlyBlocking() { return allowAiOnlyBlocking; }
    public void setAllowAiOnlyBlocking(boolean allowAiOnlyBlocking) { this.allowAiOnlyBlocking = allowAiOnlyBlocking; }
    public QualityGateDecision getCriticalAction() { return criticalAction; }
    public void setCriticalAction(QualityGateDecision criticalAction) { this.criticalAction = criticalAction; }
    public QualityGateDecision getHighAction() { return highAction; }
    public void setHighAction(QualityGateDecision highAction) { this.highAction = highAction; }
    public QualityGateDecision getMediumAction() { return mediumAction; }
    public void setMediumAction(QualityGateDecision mediumAction) { this.mediumAction = mediumAction; }
    public QualityGateDecision getLowAction() { return lowAction; }
    public void setLowAction(QualityGateDecision lowAction) { this.lowAction = lowAction; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
