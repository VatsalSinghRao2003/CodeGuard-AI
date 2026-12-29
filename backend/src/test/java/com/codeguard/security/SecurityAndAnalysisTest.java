package com.codeguard.security;

import com.codeguard.analysis.AnalysisModels.NormalizedFinding;
import com.codeguard.analysis.AnalysisModels.SourceFile;
import com.codeguard.audit.AuditService;
import com.codeguard.common.CodeGuardProperties;
import com.codeguard.github.GithubInstallationRepository;
import com.codeguard.github.GithubService;
import com.codeguard.github.WebhookEventRepository;
import com.codeguard.organization.OrganizationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class SecurityAndAnalysisTest {

    @Mock
    private GithubInstallationRepository installationRepository;

    @Mock
    private WebhookEventRepository webhookEventRepository;

    @Mock
    private OrganizationService organizationService;

    @Mock
    private AuditService auditService;

    @Test
    void secretScannerRedactsAwsGithubOpenAiAndPasswordValues() {
        String awsKey = "AKIA" + "IOSFODNN7EXAMPLE";
        String githubToken = "ghp_" + "1234567890abcdefghijklmnopqrstuvwxyz1234";
        String openAiKey = "sk-" + "proj1234567890abcdefghijklmnop";
        String password = "UltraSecretPassword!99";

        String content = String.join("\n",
                "String aws = \"" + awsKey + "\";",
                "String gh = \"" + githubToken + "\";",
                "String openai = \"" + openAiKey + "\";",
                "String password = \"" + password + "\";"
        );

        SourceFile file = new SourceFile("src/Config.java", content, "Java", 4);
        SecretScanner scanner = new SecretScanner();

        List<NormalizedFinding> findings = scanner.scan(List.of(file));

        assertThat(findings).hasSize(4);
        assertThat(findings).extracting(NormalizedFinding::ruleId)
                .containsExactlyInAnyOrder(
                        "SECRET-AWS-ACCESS-KEY",
                        "SECRET-GITHUB-TOKEN",
                        "SECRET-OPENAI-KEY",
                        "SECRET-HARDCODED-CREDENTIAL"
                );

        for (NormalizedFinding finding : findings) {
            assertThat(finding.evidence()).doesNotContain(awsKey, githubToken, openAiKey, password);
            assertThat(finding.codeSnippet()).doesNotContain(awsKey, githubToken, openAiKey, password);
        }
    }

    @Test
    void owaspAnalyzerDetectsSqlInjectionWeakHashAndCommandInjection() {
        String content = String.join("\n",
                "public class Vuln {",
                "  void q(String id) throws Exception {",
                "    stmt.executeQuery(\"SELECT * FROM users WHERE id = \" + id);",
                "    MessageDigest.getInstance(\"MD5\");",
                "    Runtime.getRuntime().exec(id);",
                "  }",
                "}"
        );

        SourceFile file = new SourceFile("src/Vuln.java", content, "Java", 7);
        OwaspSecurityAnalyzer analyzer = new OwaspSecurityAnalyzer();

        List<NormalizedFinding> findings = analyzer.analyze(List.of(file));

        assertThat(findings).extracting(NormalizedFinding::ruleId)
                .contains("OWASP-SQL-INJECTION", "OWASP-WEAK-CRYPTO", "OWASP-COMMAND-INJECTION");
    }

    @Test
    void githubWebhookSignatureVerificationAcceptsValidAndRejectsTamperedOrMissing() throws Exception {
        String secret = "test-webhook-secret-value";
        String payload = "{\"action\":\"opened\",\"number\":42}";

        CodeGuardProperties properties = new CodeGuardProperties();
        properties.getGithub().setWebhookSecret(secret);

        GithubService githubService = new GithubService(
                installationRepository,
                webhookEventRepository,
                organizationService,
                properties,
                auditService
        );

        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String validSig = "sha256=" + HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));

        assertThat(githubService.verifySignature(payload, validSig)).isTrue();
        assertThat(githubService.verifySignature(payload + " ", validSig)).isFalse();
        assertThat(githubService.verifySignature(payload, "sha256=deadbeef")).isFalse();
        assertThat(githubService.verifySignature(payload, null)).isFalse();
        assertThat(githubService.verifySignature(payload, "")).isFalse();
    }
}
