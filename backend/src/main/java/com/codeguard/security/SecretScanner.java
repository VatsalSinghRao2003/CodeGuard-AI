package com.codeguard.security;

import com.codeguard.analysis.AnalysisModels.NormalizedFinding;
import com.codeguard.analysis.AnalysisModels.SourceFile;
import com.codeguard.common.Enums.FindingCategory;
import com.codeguard.common.Enums.Severity;
import com.codeguard.common.Enums.VerificationStatus;
import com.codeguard.common.SecretRedactor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Component
public class SecretScanner {

    private record SecretRule(
            String ruleId,
            String title,
            Pattern pattern,
            Severity severity,
            String description,
            String remediation
    ) {}

    private static final List<SecretRule> RULES = List.of(
            new SecretRule(
                    "SECRET-AWS-ACCESS-KEY",
                    "Hardcoded AWS Access Key ID",
                    Pattern.compile("AKIA[0-9A-Z]{16}"),
                    Severity.CRITICAL,
                    "An AWS Access Key ID appears to be hardcoded in source code or configuration.",
                    "Revoke the exposed AWS key in IAM immediately and load credentials from IAM roles or a secret manager."
            ),
            new SecretRule(
                    "SECRET-GITHUB-TOKEN",
                    "Hardcoded GitHub Personal Access Token",
                    Pattern.compile("(ghp_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{30,}|gho_[A-Za-z0-9]{30,}|ghs_[A-Za-z0-9]{30,})"),
                    Severity.CRITICAL,
                    "A GitHub access token appears to be hardcoded in source code.",
                    "Revoke the token in GitHub Settings and inject it via secure CI/CD secrets or environment variables."
            ),
            new SecretRule(
                    "SECRET-OPENAI-KEY",
                    "Hardcoded OpenAI / Anthropic API Key",
                    Pattern.compile("sk-(?:ant-)?[A-Za-z0-9_-]{20,}"),
                    Severity.CRITICAL,
                    "An AI provider API key appears to be committed directly in source code.",
                    "Rotate the API key immediately and supply it through environment variables or a vault."
            ),
            new SecretRule(
                    "SECRET-PRIVATE-KEY",
                    "Embedded Private Key Material",
                    Pattern.compile("-----BEGIN (RSA |EC |DSA |OPENSSH )?PRIVATE KEY-----"),
                    Severity.CRITICAL,
                    "A cryptographic private key header was detected in source control.",
                    "Remove the private key from the repository, rotate the keypair, and store it in a secure keystore."
            ),
            new SecretRule(
                    "SECRET-JDBC-PASSWORD",
                    "Hardcoded Database Password in JDBC URL",
                    Pattern.compile("jdbc:(postgresql|mysql|mariadb|oracle|sqlserver)://[^\\s\"']*password=[^&\\s\"'$]+"),
                    Severity.CRITICAL,
                    "A JDBC connection string contains an inline password.",
                    "Externalize database credentials into environment variables or a secrets manager."
            ),
            new SecretRule(
                    "SECRET-HARDCODED-CREDENTIAL",
                    "Hardcoded Password, Secret, or API Key Assignment",
                    Pattern.compile("(?i)\\b(password|passwd|pwd|api[_-]?key|secret[_-]?key|client[_-]?secret|access[_-]?token|auth[_-]?token)\\s*[:=]\\s*['\"](?!\\$\\{|\\[REDACTED\\]|changeme|example|your[_-]|xxx|placeholder|test|dummy)[^'\"]{8,}['\"]"),
                    Severity.HIGH,
                    "A credential-like variable is assigned a hardcoded string literal.",
                    "Replace hardcoded credentials with environment variable lookups or vault-managed configuration."
            )
    );

    public List<NormalizedFinding> scan(List<SourceFile> files) {
        List<NormalizedFinding> findings = new ArrayList<>();
        for (SourceFile file : files) {
            if (isLikelyTestFixture(file.path())) {
                continue;
            }
            String[] lines = file.lines();
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i];
                if (line.isBlank() || line.length() > 2000) {
                    continue;
                }
                int lineNumber = i + 1;
                for (SecretRule rule : RULES) {
                    if (rule.pattern().matcher(line).find()) {
                        String redactedLine = SecretRedactor.redact(line.trim());
                        if (redactedLine.equals(line.trim()) && line.trim().length() > 16) {
                            redactedLine = "[REDACTED SECRET MATCH]";
                        }
                        findings.add(new NormalizedFinding(
                                rule.ruleId(),
                                null,
                                rule.title(),
                                FindingCategory.SECRET,
                                rule.severity(),
                                file.path(),
                                lineNumber,
                                lineNumber,
                                redactedLine,
                                redactedLine,
                                rule.description() + " The detected secret value has been redacted.",
                                "Exposed credentials can allow unauthorized access, data exfiltration, or account takeover.",
                                rule.remediation(),
                                "Replace the literal value with System.getenv(\"...\") or externalized secret configuration.",
                                "codeguard-secret-scanner",
                                VerificationStatus.CONFIRMED,
                                0.95,
                                "CWE-798",
                                "A07:2021-Identification and Authentication Failures",
                                false
                        ));
                        break;
                    }
                }
            }
        }
        return findings;
    }

    private boolean isLikelyTestFixture(String path) {
        if (path == null) return false;
        String lower = path.toLowerCase();
        return lower.endsWith(".md") || lower.endsWith(".txt");
    }
}
