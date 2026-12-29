package com.codeguard.qualitygate;

import com.codeguard.auth.AuthenticatedUser;
import com.codeguard.common.Enums.QualityGateDecision;
import com.codeguard.organization.OrganizationService;
import com.codeguard.qualitygate.QualityGateService.PolicyUpdateRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/quality-policies")
public class QualityPolicyController {
    private final QualityGateService qualityGateService;
    private final OrganizationService orgService;

    public QualityPolicyController(QualityGateService qualityGateService, OrganizationService orgService) {
        this.qualityGateService = qualityGateService;
        this.orgService = orgService;
    }

    public record UpdatePolicyPayload(
            @Size(max = 150) String name,
            @Min(0) int maxCriticalFindings,
            @Min(0) int maxHighFindings,
            @Min(0) int maxMediumFindings,
            boolean blockOnSecrets,
            boolean blockOnBreakingApi,
            boolean allowAiOnlyBlocking,
            QualityGateDecision criticalAction,
            QualityGateDecision highAction,
            QualityGateDecision mediumAction,
            QualityGateDecision lowAction
    ) {}

    @GetMapping
    public QualityPolicy getActive(@AuthenticationPrincipal AuthenticatedUser user,
                                   @RequestParam(required = false) UUID organizationId) {
        UUID orgId = organizationId != null ? organizationId : orgService.resolveDefaultOrganizationId(user);
        return qualityGateService.getActivePolicyForUser(orgId, user);
    }

    @GetMapping("/history")
    public List<QualityPolicy> history(@AuthenticationPrincipal AuthenticatedUser user,
                                       @RequestParam(required = false) UUID organizationId) {
        UUID orgId = organizationId != null ? organizationId : orgService.resolveDefaultOrganizationId(user);
        return qualityGateService.listHistory(orgId, user);
    }

    @PostMapping
    public QualityPolicy create(@AuthenticationPrincipal AuthenticatedUser user,
                                @RequestParam(required = false) UUID organizationId,
                                @Valid @RequestBody UpdatePolicyPayload req) {
        UUID orgId = organizationId != null ? organizationId : orgService.resolveDefaultOrganizationId(user);
        return qualityGateService.updatePolicy(orgId, user, new PolicyUpdateRequest(
                req.name(),
                req.maxCriticalFindings(),
                req.maxHighFindings(),
                req.maxMediumFindings(),
                req.blockOnSecrets(),
                req.blockOnBreakingApi(),
                req.allowAiOnlyBlocking(),
                req.criticalAction(),
                req.highAction(),
                req.mediumAction(),
                req.lowAction()
        ));
    }

    @PutMapping("/{id}")
    public QualityPolicy updateById(@AuthenticationPrincipal AuthenticatedUser user,
                                    @PathVariable UUID id,
                                    @Valid @RequestBody UpdatePolicyPayload req) {
        return qualityGateService.updatePolicyById(id, user, new PolicyUpdateRequest(
                req.name(),
                req.maxCriticalFindings(),
                req.maxHighFindings(),
                req.maxMediumFindings(),
                req.blockOnSecrets(),
                req.blockOnBreakingApi(),
                req.allowAiOnlyBlocking(),
                req.criticalAction(),
                req.highAction(),
                req.mediumAction(),
                req.lowAction()
        ));
    }

    @PutMapping
    public QualityPolicy update(@AuthenticationPrincipal AuthenticatedUser user,
                                @RequestParam(required = false) UUID organizationId,
                                @Valid @RequestBody UpdatePolicyPayload req) {
        UUID orgId = organizationId != null ? organizationId : orgService.resolveDefaultOrganizationId(user);
        return qualityGateService.updatePolicy(orgId, user, new PolicyUpdateRequest(
                req.name(),
                req.maxCriticalFindings(),
                req.maxHighFindings(),
                req.maxMediumFindings(),
                req.blockOnSecrets(),
                req.blockOnBreakingApi(),
                req.allowAiOnlyBlocking(),
                req.criticalAction(),
                req.highAction(),
                req.mediumAction(),
                req.lowAction()
        ));
    }
}
