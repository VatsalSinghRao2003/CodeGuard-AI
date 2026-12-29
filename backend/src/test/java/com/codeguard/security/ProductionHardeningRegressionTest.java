package com.codeguard.security;

import com.codeguard.ai.OllamaAiProvider;
import com.codeguard.analysis.AnalysisModels.NormalizedFinding;
import com.codeguard.analysis.SarifExporter;
import com.codeguard.common.CodeGuardProperties;
import com.codeguard.common.Enums.FindingCategory;
import com.codeguard.common.Enums.QualityGateDecision;
import com.codeguard.common.Enums.Severity;
import com.codeguard.common.Enums.VerificationStatus;
import com.codeguard.common.ProductionConfigValidator;
import com.codeguard.common.SecretRedactor;
import com.codeguard.github.GithubService;
import com.codeguard.qualitygate.QualityGateService;
import com.codeguard.qualitygate.QualityPolicy;
import com.codeguard.qualitygate.QualityPolicyRepository;
import com.codeguard.review.Finding;
import com.codeguard.review.Review;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProductionHardeningRegressionTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void productionConfigValidatorRejectsWeakSecretAndWildcardCors() {
        CodeGuardProperties props = new CodeGuardProperties();
        props.getSecurity().setJwtSecret("short-dev-only-secret");
        ProductionConfigValidator validator = new ProductionConfigValidator(props);

        assertThatThrownBy(() -> validator.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class);

        props.getSecurity().setJwtSecret("a".repeat(64));
        props.getCors().setAllowedOrigins(List.of("*"));
        assertThatThrownBy(() -> validator.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class);

        props.getCors().setAllowedOrigins(List.of("https://app.example.com"));
        props.getAi().setLocalOnly(true);
        props.getAi().setProvider("openai");
        props.getAi().getOpenai().setBaseUrl("https://api.openai.com/v1");
        assertThatThrownBy(() -> validator.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class);

        // Valid prod config passes
        props.getAi().setProvider("none");
        validator.run(new DefaultApplicationArguments());
    }

    @Test
    void secretRedactorMasksAnthropicGoogleSlackAndBearerTokens() {
        assertThat(SecretRedactor.redact("AIzaSyD-1234567890abcdefghijklmnopqrstuvwx")).doesNotContain("1234567890");
        assertThat(SecretRedactor.redact("sk-ant-api03-1234567890abcdefghijklmnop")).doesNotContain("1234567890");
        assertThat(SecretRedactor.redact("xoxb-123456789012-abcdef")).doesNotContain("123456789012");
        assertThat(SecretRedactor.redact("Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.abcdef1234567890.sig"))
                .contains("Bearer [REDACTED]");
        assertThat(SecretRedactor.redact(null)).isNull();
    }

    @Test
    void sarifExporterProducesValidSarif210AndRedactsSecrets() throws Exception {
        SarifExporter exporter = new SarifExporter(objectMapper);
        SarifExporter.SarifFinding f = new SarifExporter.SarifFinding(
                "OWASP-SQL-INJECTION",
                "fp-1",
                "SQL Injection",
                "SECURITY",
                Severity.CRITICAL,
                "src/UserDao.java",
                42,
                42,
                "Unsafe query with sk-ant-api03-1234567890abcdefghijklmnop",
                "stmt.execute(sql)",
                "Use parameterized queries",
                "codeguard-owasp-analyzer",
                "PROBABLE",
                0.9,
                "CWE-89",
                "A03:2021-Injection",
                "OPEN",
                false
        );

        String sarif = exporter.export(UUID.randomUUID(), "demo-repo", List.of(f));
        JsonNode root = objectMapper.readTree(sarif);
        assertThat(root.path("version").asText()).isEqualTo("2.1.0");
        assertThat(root.path("runs").get(0).path("results").get(0).path("level").asText()).isEqualTo("error");
        assertThat(sarif).doesNotContain("sk-ant-api03-1234567890abcdefghijklmnop");
    }

    @Test
    void qualityGateEscalatesOnScannerFailureAndIncompleteCoverage() {
        QualityPolicyRepository repo = mock(QualityPolicyRepository.class);
        UUID orgId = UUID.randomUUID();
        QualityPolicy policy = new QualityPolicy();
        policy.setOrganizationId(orgId);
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
        when(repo.findFirstByOrganizationIdAndActiveTrueOrderByVersionDesc(orgId)).thenReturn(Optional.of(policy));

        QualityGateService svc = new QualityGateService(repo, null, null);
        var incomplete = svc.evaluate(orgId, 0, 0, 0, false, false, false, false, true);
        assertThat(incomplete.decision()).isEqualTo(QualityGateDecision.WARN);

        var scannerFail = svc.evaluate(orgId, 0, 0, 0, false, false, false, true, false);
        assertThat(scannerFail.decision()).isEqualTo(QualityGateDecision.REQUIRE_HUMAN_APPROVAL);
    }

    @Test
    void ollamaLocalOnlyBlocksRemoteHosts() {
        CodeGuardProperties props = new CodeGuardProperties();
        props.getAi().setLocalOnly(true);
        props.getAi().getOllama().setBaseUrl("https://evil.example.com:11434");
        OllamaAiProvider provider = new OllamaAiProvider(props, objectMapper);
        assertThat(provider.isAvailable()).isFalse();
        assertThat(provider.listModels()).isEmpty();
        assertThat(provider.embed("hello")).isEmpty();
    }

    @Test
    void githubCheckSummaryEscalatesOnScannerFailure() {
        GithubService svc = new GithubService(null, null, null, new CodeGuardProperties(), null);
        var res = svc.formatCheckSummary(new GithubService.CheckSummaryRequest(
                "PASS", 0, 0, 0, 0, 0, "All checks passed", true, false, UUID.randomUUID().toString()));
        assertThat(res.conclusion()).isEqualTo("neutral");
    }
}
