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
public class OwaspSecurityAnalyzer {

    private record SecurityRule(
            String ruleId,
            String title,
            Pattern pattern,
            Severity severity,
            String cweId,
            String owaspCategory,
            String description,
            String impact,
            String remediation,
            String suggestedFix
    ) {}

    private static final List<SecurityRule> RULES = List.of(
            new SecurityRule(
                    "OWASP-SQL-INJECTION",
                    "Potential SQL Injection via String Concatenation",
                    Pattern.compile("(?i)(executeQuery|executeUpdate|createQuery|createNativeQuery|rawQuery|cursor\\.execute|db\\.query)\\s*\\(\\s*([\"'`].*(SELECT|INSERT|UPDATE|DELETE).*[\"']\\s*\\+|f[\"'].*(SELECT|INSERT|UPDATE|DELETE)|`.*\\$\\{.*(SELECT|INSERT|UPDATE|DELETE))"),
                    Severity.CRITICAL,
                    "CWE-89",
                    "A03:2021-Injection",
                    "A SQL query appears to be constructed using dynamic string concatenation or interpolation.",
                    "Attackers can manipulate query logic to read, modify, or delete arbitrary database data.",
                    "Use parameterized queries, PreparedStatement, or JPA named/positional parameters.",
                    "PreparedStatement ps = conn.prepareStatement(\"SELECT * FROM users WHERE id = ?\"); ps.setString(1, id);"
            ),
            new SecurityRule(
                    "OWASP-SQL-CONCAT-INLINE",
                    "Dynamic SQL String Built with Concatenation",
                    Pattern.compile("(?i)[\"'](SELECT|INSERT|UPDATE|DELETE)\\s+.{0,120}\\b(WHERE|VALUES|SET)\\b.{0,80}[\"']\\s*\\+\\s*[a-zA-Z_]"),
                    Severity.HIGH,
                    "CWE-89",
                    "A03:2021-Injection",
                    "SQL statement string is concatenated directly with a variable.",
                    "If the concatenated value originates from user input, this enables SQL injection.",
                    "Bind variables as query parameters instead of concatenating them into SQL text.",
                    null
            ),
            new SecurityRule(
                    "OWASP-COMMAND-INJECTION",
                    "Potential OS Command Injection",
                    Pattern.compile("(?i)(Runtime\\.getRuntime\\(\\)\\.exec\\s*\\(|ProcessBuilder\\s*\\(.*\\+|os\\.system\\s*\\(|child_process\\.exec\\s*\\()"),
                    Severity.CRITICAL,
                    "CWE-78",
                    "A03:2021-Injection",
                    "A system command is invoked dynamically. If untrusted input reaches this call, command injection is possible.",
                    "Remote attackers could execute arbitrary OS commands with the privileges of the application process.",
                    "Avoid invoking a shell; pass fixed executables and arguments as separate list elements and strictly validate input.",
                    null
            ),
            new SecurityRule(
                    "OWASP-PATH-TRAVERSAL",
                    "Potential Path Traversal on Dynamic File Path",
                    Pattern.compile("(?i)(new\\s+File\\s*\\(|Paths\\.get\\s*\\(|Files\\.(readAll|newInputStream|write)\\s*\\(|fs\\.readFile\\w*\\s*\\().*(request|param|input|user|filename|fileName|path|\\+)"),
                    Severity.HIGH,
                    "CWE-22",
                    "A01:2021-Broken Access Control",
                    "A file operation uses a dynamically constructed path without evident canonical containment checks.",
                    "Attackers may use '../' sequences to read or overwrite arbitrary files outside the intended directory.",
                    "Normalize and resolve paths, then verify target.normalize().startsWith(baseDir.normalize()).",
                    "Path safe = baseDir.resolve(userInput).normalize(); if (!safe.startsWith(baseDir)) throw new SecurityException();"
            ),
            new SecurityRule(
                    "OWASP-WEAK-CRYPTO",
                    "Weak Cryptographic Algorithm (MD5 / SHA-1 / DES / ECB)",
                    Pattern.compile("(?i)(MessageDigest\\.getInstance\\(\\s*\"(MD5|SHA-?1)\"|Cipher\\.getInstance\\(\\s*\"(DES|AES/ECB|RC4)|hashlib\\.(md5|sha1)\\(|createHash\\(\\s*['\"](md5|sha1)['\"]\\))"),
                    Severity.MEDIUM,
                    "CWE-327",
                    "A02:2021-Cryptographic Failures",
                    "A deprecated or cryptographically weak hash or cipher algorithm is used.",
                    "Weak algorithms are vulnerable to collisions, brute-force, or pattern-leakage attacks.",
                    "Use SHA-256/SHA-512 for hashing, bcrypt/Argon2 for passwords, and AES-GCM for symmetric encryption.",
                    "MessageDigest.getInstance(\"SHA-256\")"
            ),
            new SecurityRule(
                    "OWASP-PERMISSIVE-CORS",
                    "Overly Permissive CORS Configuration",
                    Pattern.compile("(?i)(allowedOrigins\\s*\\(\\s*\"\\*\"|Access-Control-Allow-Origin[\"']?\\s*[:=,]\\s*[\"']\\*|@CrossOrigin\\s*\\(\\s*origins\\s*=\\s*\"\\*\")"),
                    Severity.MEDIUM,
                    "CWE-942",
                    "A05:2021-Security Misconfiguration",
                    "CORS allows wildcard '*' origins, permitting any external website to issue cross-origin requests.",
                    "Weakens browser origin isolation and may expose sensitive API responses to malicious sites.",
                    "Restrict allowed origins to an explicit allowlist loaded from environment configuration.",
                    null
            ),
            new SecurityRule(
                    "OWASP-CSRF-DISABLED",
                    "CSRF Protection Explicitly Disabled",
                    Pattern.compile("(?i)(csrf\\s*\\(\\s*\\)\\s*\\.\\s*disable\\s*\\(\\)|AbstractHttpConfigurer::disable|csrf\\.disable\\s*\\(\\))"),
                    Severity.LOW,
                    "CWE-352",
                    "A01:2021-Broken Access Control",
                    "CSRF protection is disabled. Safe only for strictly stateless bearer-token APIs without cookie auth.",
                    "If cookie-based sessions are used anywhere, attackers can trigger state-changing requests via CSRF.",
                    "Verify all authentication uses non-cookie headers; otherwise re-enable CSRF token validation.",
                    null
            ),
            new SecurityRule(
                    "OWASP-SSL-DISABLED",
                    "TLS/SSL Certificate Verification Disabled",
                    Pattern.compile("(?i)(verify\\s*=\\s*False|rejectUnauthorized\\s*:\\s*false|InsecureSkipVerify\\s*:\\s*true|ALLOW_ALL_HOSTNAME_VERIFIER|X509TrustManager)"),
                    Severity.HIGH,
                    "CWE-295",
                    "A07:2021-Identification and Authentication Failures",
                    "TLS certificate or hostname verification appears to be disabled.",
                    "Enables man-in-the-middle (MitM) interception and tampering of encrypted traffic.",
                    "Always keep TLS certificate verification enabled and configure proper trust stores instead.",
                    null
            ),
            new SecurityRule(
                    "OWASP-SSRF-INDICATOR",
                    "Potential Server-Side Request Forgery (SSRF)",
                    Pattern.compile("(?i)(restTemplate\\.(getFor|exchange|postFor)|httpClient\\.send|requests\\.(get|post)|fetch\\(|axios\\.(get|post))\\s*\\(\\s*(url|uri|target|endpoint|request\\.get)"),
                    Severity.HIGH,
                    "CWE-918",
                    "A10:2021-Server-Side Request Forgery",
                    "An outbound HTTP request is made using a dynamic URL variable.",
                    "If controlled by user input, attackers can probe internal metadata services or private network hosts.",
                    "Validate target URLs against an explicit scheme/host allowlist and block loopback/private IP ranges.",
                    null
            ),
            new SecurityRule(
                    "OWASP-HARDCODED-JWT-SECRET",
                    "Hardcoded JWT Signing Secret",
                    Pattern.compile("(?i)(Keys\\.hmacShaKeyFor\\(\\s*\"[^\"]{6,}\"|jwt\\.sign\\([^,]+,\\s*['\"][^'\"]{6,}['\"]|jwt\\.secret\\s*[:=]\\s*['\"]?(?!\\$\\{)[A-Za-z0-9+/=_-]{16,})"),
                    Severity.CRITICAL,
                    "CWE-798",
                    "A02:2021-Cryptographic Failures",
                    "A JWT signing secret appears to be hardcoded.",
                    "Anyone with access to the repository can forge arbitrary valid authentication tokens.",
                    "Generate a strong random secret and load it exclusively from environment variables or a vault.",
                    null
            ),
            new SecurityRule(
                    "OWASP-UNSAFE-DESERIALIZATION",
                    "Unsafe Deserialization Call",
                    Pattern.compile("(ObjectInputStream\\s*\\(|\\.readObject\\s*\\(|new\\s+XMLDecoder\\s*\\()"),
                    Severity.HIGH,
                    "CWE-502",
                    "A08:2021-Software and Data Integrity Failures",
                    "Java native deserialization can execute arbitrary gadget chains on untrusted payloads.",
                    "Can lead to remote code execution (RCE) if deserializing attacker-controlled bytes.",
                    "Use safe structured formats like JSON/Protobuf with strict schema validation or configure ObjectInputFilter.",
                    null
            )
    );

    public List<NormalizedFinding> analyze(List<SourceFile> files) {
        List<NormalizedFinding> findings = new ArrayList<>();
        for (SourceFile file : files) {
            if ("Markdown".equalsIgnoreCase(file.language()) || "JSON".equalsIgnoreCase(file.language())) {
                continue;
            }
            String[] lines = file.lines();
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i];
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("#")) {
                    continue;
                }
                int lineNumber = i + 1;
                for (SecurityRule rule : RULES) {
                    if (rule.pattern().matcher(line).find()) {
                        String redacted = SecretRedactor.redact(trimmed);
                        findings.add(new NormalizedFinding(
                                rule.ruleId(),
                                null,
                                rule.title(),
                                FindingCategory.SECURITY,
                                rule.severity(),
                                file.path(),
                                lineNumber,
                                lineNumber,
                                redacted,
                                redacted,
                                rule.description(),
                                rule.impact(),
                                rule.remediation(),
                                rule.suggestedFix(),
                                "codeguard-owasp-analyzer",
                                VerificationStatus.PROBABLE,
                                0.80,
                                rule.cweId(),
                                rule.owaspCategory(),
                                false
                        ));
                    }
                }
            }
        }
        return findings;
    }
}
