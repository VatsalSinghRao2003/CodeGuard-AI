package com.codeguard.qualitygate;

import com.codeguard.audit.AuditService;
import com.codeguard.common.Enums.QualityGateDecision;
import com.codeguard.organization.OrganizationService;
import com.codeguard.qualitygate.QualityGateService.QualityGateResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QualityGateServiceTest {

    @Mock
    private QualityPolicyRepository policyRepository;

    @Mock
    private OrganizationService orgService;

    @Mock
    private AuditService auditService;

    private QualityGateService service;
    private UUID orgId;
    private QualityPolicy policy;

    @BeforeEach
    void setUp() {
        service = new QualityGateService(policyRepository, orgService, auditService);
        orgId = UUID.randomUUID();
        policy = new QualityPolicy();
        policy.setOrganizationId(orgId);
        policy.setName("Test Policy");
        policy.setVersion(2);
        policy.setActive(true);
        policy.setMaxCriticalFindings(0);
        policy.setMaxHighFindings(3);
        policy.setMaxMediumFindings(10);
        policy.setBlockOnSecrets(true);
        policy.setBlockOnBreakingApi(true);
        policy.setAllowAiOnlyBlocking(false);
        policy.setCriticalAction(QualityGateDecision.BLOCK);
        policy.setHighAction(QualityGateDecision.REQUIRE_HUMAN_APPROVAL);
        policy.setMediumAction(QualityGateDecision.WARN);
        policy.setLowAction(QualityGateDecision.PASS);

        when(policyRepository.findFirstByOrganizationIdAndActiveTrueOrderByVersionDesc(orgId))
                .thenReturn(Optional.of(policy));
    }

    @Test
    void returnsPassWhenAllThresholdsSatisfied() {
        QualityGateResult result = service.evaluate(orgId, 0, 2, 5, false, false, false);

        assertThat(result.decision()).isEqualTo(QualityGateDecision.PASS);
        assertThat(result.policyVersion()).isEqualTo(2);
        assertThat(result.reason()).contains("satisfied");
    }

    @Test
    void returnsWarnWhenMediumFindingsExceedThreshold() {
        QualityGateResult result = service.evaluate(orgId, 0, 0, 15, false, false, false);

        assertThat(result.decision()).isEqualTo(QualityGateDecision.WARN);
        assertThat(result.reason()).contains("medium finding(s) exceed max 10");
    }

    @Test
    void returnsRequireHumanApprovalWhenHighFindingsExceedThreshold() {
        QualityGateResult result = service.evaluate(orgId, 0, 4, 0, false, false, false);

        assertThat(result.decision()).isEqualTo(QualityGateDecision.REQUIRE_HUMAN_APPROVAL);
        assertThat(result.reason()).contains("high finding(s) exceed max 3");
    }

    @Test
    void returnsBlockWhenDeterministicCriticalFindingExceedsThreshold() {
        QualityGateResult result = service.evaluate(orgId, 1, 0, 0, false, false, false);

        assertThat(result.decision()).isEqualTo(QualityGateDecision.BLOCK);
        assertThat(result.reason()).contains("critical finding(s) exceed max 0");
    }

    @Test
    void blocksOnExposedSecretWhenEnabled() {
        QualityGateResult result = service.evaluate(orgId, 0, 0, 0, true, false, false);

        assertThat(result.decision()).isEqualTo(QualityGateDecision.BLOCK);
        assertThat(result.reason()).contains("Exposed secret detected");
    }

    @Test
    void doesNotBlockOnSecretWhenDisabled() {
        policy.setBlockOnSecrets(false);
        QualityGateResult result = service.evaluate(orgId, 0, 0, 0, true, false, false);

        assertThat(result.decision()).isEqualTo(QualityGateDecision.PASS);
    }

    @Test
    void blocksOnBreakingApiWhenEnabled() {
        QualityGateResult result = service.evaluate(orgId, 0, 0, 0, false, true, false);

        assertThat(result.decision()).isEqualTo(QualityGateDecision.BLOCK);
        assertThat(result.reason()).contains("Breaking API compatibility change detected");
    }

    @Test
    void doesNotBlockOnBreakingApiWhenDisabled() {
        policy.setBlockOnBreakingApi(false);
        QualityGateResult result = service.evaluate(orgId, 0, 0, 0, false, true, false);

        assertThat(result.decision()).isEqualTo(QualityGateDecision.PASS);
    }

    @Test
    void escalatesAiOnlyCriticalFindingToRequireHumanApprovalWhenAiOnlyBlockingDisabled() {
        policy.setAllowAiOnlyBlocking(false);
        policy.setCriticalAction(QualityGateDecision.BLOCK);

        QualityGateResult result = service.evaluate(orgId, 1, 0, 0, false, false, true);

        assertThat(result.decision()).isEqualTo(QualityGateDecision.REQUIRE_HUMAN_APPROVAL);
        assertThat(result.reason()).contains("AI-only blocking disabled");
    }

    @Test
    void allowsAiOnlyCriticalFindingToBlockWhenAiOnlyBlockingEnabled() {
        policy.setAllowAiOnlyBlocking(true);
        policy.setCriticalAction(QualityGateDecision.BLOCK);

        QualityGateResult result = service.evaluate(orgId, 1, 0, 0, false, false, true);

        assertThat(result.decision()).isEqualTo(QualityGateDecision.BLOCK);
    }
}
