package com.codeguard.qualitygate;

import com.codeguard.audit.AuditService;
import com.codeguard.auth.AuthenticatedUser;
import com.codeguard.common.ApiException;
import com.codeguard.common.Enums.QualityGateDecision;
import com.codeguard.common.Enums.Role;
import com.codeguard.organization.OrganizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class QualityGateService {
    private final QualityPolicyRepository policyRepository;
    private final OrganizationService orgService;
    private final AuditService auditService;

    public QualityGateService(QualityPolicyRepository policyRepository,
                              OrganizationService orgService,
                              AuditService auditService) {
        this.policyRepository = policyRepository;
        this.orgService = orgService;
        this.auditService = auditService;
    }

    public record QualityGateResult(
            QualityGateDecision decision,
            String reason,
            int policyVersion
    ) {}

    public record PolicyUpdateRequest(
            String name,
            int maxCriticalFindings,
            int maxHighFindings,
            int maxMediumFindings,
            boolean blockOnSecrets,
            boolean blockOnBreakingApi,
            boolean allowAiOnlyBlocking,
            QualityGateDecision criticalAction,
            QualityGateDecision highAction,
            QualityGateDecision mediumAction,
            QualityGateDecision lowAction
    ) {}

    @Transactional
    public QualityPolicy createDefaultPolicy(UUID organizationId) {
        return policyRepository.findFirstByOrganizationIdAndActiveTrueOrderByVersionDesc(organizationId)
                .orElseGet(() -> {
                    QualityPolicy policy = new QualityPolicy();
                    policy.setOrganizationId(organizationId);
                    policy.setName("Default Enterprise Policy");
                    policy.setVersion(1);
                    policy.setActive(true);
                    policy.setMaxCriticalFindings(0);
                    policy.setMaxHighFindings(3);
                    policy.setMaxMediumFindings(25);
                    policy.setBlockOnSecrets(true);
                    policy.setBlockOnBreakingApi(true);
                    policy.setAllowAiOnlyBlocking(false);
                    policy.setCriticalAction(QualityGateDecision.BLOCK);
                    policy.setHighAction(QualityGateDecision.REQUIRE_HUMAN_APPROVAL);
                    policy.setMediumAction(QualityGateDecision.WARN);
                    policy.setLowAction(QualityGateDecision.PASS);
                    return policyRepository.save(policy);
                });
    }

    @Transactional
    public QualityPolicy getActivePolicy(UUID organizationId) {
        return createDefaultPolicy(organizationId);
    }

    public QualityPolicy getActivePolicyForUser(UUID organizationId, AuthenticatedUser user) {
        orgService.requireMembership(organizationId, user);
        return getActivePolicy(organizationId);
    }

    public List<QualityPolicy> listHistory(UUID organizationId, AuthenticatedUser user) {
        orgService.requireMembership(organizationId, user);
        return policyRepository.findByOrganizationIdOrderByVersionDesc(organizationId);
    }

    @Transactional
    public QualityPolicy updatePolicyById(UUID policyId, AuthenticatedUser user, PolicyUpdateRequest req) {
        QualityPolicy target = policyRepository.findById(policyId)
                .orElseThrow(() -> ApiException.notFound("Quality policy not found"));
        return updatePolicy(target.getOrganizationId(), user, req);
    }

    @Transactional
    public QualityPolicy updatePolicy(UUID organizationId, AuthenticatedUser user, PolicyUpdateRequest req) {
        orgService.requireRole(organizationId, user, Set.of(Role.ORGANIZATION_ADMIN));
        QualityPolicy current = getActivePolicy(organizationId);
        int nextVersion = current.getVersion() + 1;

        current.setActive(false);
        policyRepository.save(current);

        QualityPolicy updated = new QualityPolicy();
        updated.setOrganizationId(organizationId);
        updated.setName(req.name() != null && !req.name().isBlank() ? req.name().trim() : current.getName());
        updated.setVersion(nextVersion);
        updated.setActive(true);
        updated.setMaxCriticalFindings(Math.max(0, req.maxCriticalFindings()));
        updated.setMaxHighFindings(Math.max(0, req.maxHighFindings()));
        updated.setMaxMediumFindings(Math.max(0, req.maxMediumFindings()));
        updated.setBlockOnSecrets(req.blockOnSecrets());
        updated.setBlockOnBreakingApi(req.blockOnBreakingApi());
        updated.setAllowAiOnlyBlocking(req.allowAiOnlyBlocking());
        updated.setCriticalAction(req.criticalAction() != null ? req.criticalAction() : current.getCriticalAction());
        updated.setHighAction(req.highAction() != null ? req.highAction() : current.getHighAction());
        updated.setMediumAction(req.mediumAction() != null ? req.mediumAction() : current.getMediumAction());
        updated.setLowAction(req.lowAction() != null ? req.lowAction() : current.getLowAction());
        updated = policyRepository.save(updated);

        auditService.record(organizationId, user.id(), user.email(),
                "QUALITY_POLICY_UPDATED", "QUALITY_POLICY", updated.getId().toString(),
                "Updated quality policy to version " + nextVersion, null);
        return updated;
    }

    /**
     * Evaluates deterministic and (optionally) AI-only findings against the organization's active quality policy.
     *
     * @param organizationId organization owning the review
     * @param criticalCount  total critical findings (deterministic + AI)
     * @param highCount      total high findings
     * @param mediumCount    total medium findings
     * @param hasSecret      whether any confirmed/probable secret was detected
     * @param hasBreakingApi whether any breaking API compatibility finding was detected
     * @param hasOnlyAiCriticalOrHigh true when all critical/high findings are AI-only without deterministic backing
     */
    public QualityGateResult evaluate(UUID organizationId,
                                      int criticalCount,
                                      int highCount,
                                      int mediumCount,
                                      boolean hasSecret,
                                      boolean hasBreakingApi,
                                      boolean hasOnlyAiCriticalOrHigh) {
        return evaluate(organizationId, criticalCount, highCount, mediumCount,
                hasSecret, hasBreakingApi, hasOnlyAiCriticalOrHigh, false, false);
    }

    /**
     * Evaluates deterministic and (optionally) AI-only findings against the organization's active quality policy,
     * escalating when scanners fail or coverage is incomplete so degraded runs never silently pass.
     *
     * @param organizationId          organization owning the review
     * @param criticalCount           total critical findings (deterministic + AI)
     * @param highCount               total high findings
     * @param mediumCount             total medium findings
     * @param hasSecret               whether any confirmed/probable secret was detected
     * @param hasBreakingApi          whether any breaking API compatibility finding was detected
     * @param hasOnlyAiCriticalOrHigh true when all critical/high findings are AI-only without deterministic backing
     * @param hasScannerFailure       true when one or more deterministic scanners failed during analysis
     * @param incompleteCoverage      true when scan coverage was incomplete (e.g., skipped files or truncated analysis)
     */
    public QualityGateResult evaluate(UUID organizationId,
                                      int criticalCount,
                                      int highCount,
                                      int mediumCount,
                                      boolean hasSecret,
                                      boolean hasBreakingApi,
                                      boolean hasOnlyAiCriticalOrHigh,
                                      boolean hasScannerFailure,
                                      boolean incompleteCoverage) {
        QualityPolicy policy = getActivePolicy(organizationId);
        List<String> reasons = new ArrayList<>();
        QualityGateDecision decision = QualityGateDecision.PASS;

        if (policy.isBlockOnSecrets() && hasSecret) {
            decision = escalate(decision, QualityGateDecision.BLOCK);
            reasons.add("Exposed secret detected");
        }

        if (policy.isBlockOnBreakingApi() && hasBreakingApi) {
            decision = escalate(decision, QualityGateDecision.BLOCK);
            reasons.add("Breaking API compatibility change detected");
        }

        if (criticalCount > policy.getMaxCriticalFindings()) {
            QualityGateDecision action = policy.getCriticalAction();
            if (hasOnlyAiCriticalOrHigh && !policy.isAllowAiOnlyBlocking() && action == QualityGateDecision.BLOCK) {
                action = QualityGateDecision.REQUIRE_HUMAN_APPROVAL;
                reasons.add(criticalCount + " critical finding(s) exceed max " + policy.getMaxCriticalFindings()
                        + " (AI-only blocking disabled; escalated to human approval)");
            } else {
                reasons.add(criticalCount + " critical finding(s) exceed max " + policy.getMaxCriticalFindings());
            }
            decision = escalate(decision, action);
        }

        if (highCount > policy.getMaxHighFindings()) {
            QualityGateDecision action = policy.getHighAction();
            if (hasOnlyAiCriticalOrHigh && !policy.isAllowAiOnlyBlocking() && action == QualityGateDecision.BLOCK) {
                action = QualityGateDecision.REQUIRE_HUMAN_APPROVAL;
                reasons.add(highCount + " high finding(s) exceed max " + policy.getMaxHighFindings()
                        + " (AI-only blocking disabled; escalated to human approval)");
            } else {
                reasons.add(highCount + " high finding(s) exceed max " + policy.getMaxHighFindings());
            }
            decision = escalate(decision, action);
        }

        if (mediumCount > policy.getMaxMediumFindings()) {
            decision = escalate(decision, policy.getMediumAction());
            reasons.add(mediumCount + " medium finding(s) exceed max " + policy.getMaxMediumFindings());
        }

        if (hasScannerFailure) {
            decision = escalate(decision, QualityGateDecision.REQUIRE_HUMAN_APPROVAL);
            reasons.add("One or more deterministic scanners failed; manual approval required");
        }

        if (incompleteCoverage) {
            decision = escalate(decision, QualityGateDecision.WARN);
            reasons.add("Scan coverage was incomplete; review may be missing findings");
        }

        if (reasons.isEmpty()) {
            return new QualityGateResult(QualityGateDecision.PASS, "All quality policy thresholds satisfied", policy.getVersion());
        }
        return new QualityGateResult(decision, String.join("; ", reasons), policy.getVersion());
    }

    private QualityGateDecision escalate(QualityGateDecision current, QualityGateDecision candidate) {
        return rank(candidate) > rank(current) ? candidate : current;
    }

    private int rank(QualityGateDecision decision) {
        return switch (decision) {
            case PASS -> 0;
            case WARN -> 1;
            case REQUIRE_HUMAN_APPROVAL -> 2;
            case BLOCK -> 3;
        };
    }
}
