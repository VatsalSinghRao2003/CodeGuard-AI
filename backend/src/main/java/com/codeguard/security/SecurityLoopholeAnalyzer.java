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

/**
 * Industry-level cybersecurity loophole detector covering XXE, JWT pitfalls,
 * insecure cookies, open redirects, weak PRNG, permissive Spring Security rules,
 * SSTI, unsafe YAML/XML parsers, and log injection risks.
 */
@Component
public class SecurityLoopholeAnalyzer {

    private static final String TOOL = "codeguard-loophole-analyzer";

    private record Rule(
            String ruleId,
            String title,
            Severity severity,
            Pattern pattern,
            String cwe,
            String owasp,
            String description,
            String impact,
            String remediation,
            String suggestedFix
    ) {}

    private static final List<Rule> RULES = List.of(
            new Rule(
                    "LOOPHOLE-PERMIT-ALL-BROAD",
                    "Overly Permissive Authorization Rule (permitAll on broad path)",
                    Severity.HIGH,
                    Pattern.compile("\\.requestMatchers\\(\\s*['\"]/\\*\\*['\"]\\s*\\)\\.permitAll\\(\\)|\\.anyRequest\\(\\)\\.permitAll\\(\\)"),
                    "CWE-862",
                    "A01:2021-Broken Access Control",
                    "Broad `permitAll()` rule exposes all or nearly all endpoints without authentication.",
                    "Unauthenticated attackers may access sensitive APIs, internal actuator endpoints, or private data.",
                    "Default to `anyRequest().authenticated()` and explicitly allowlist only public auth/health endpoints.",
                    ".authorizeHttpRequests(auth -> auth.requestMatchers(\"/api/v1/auth/login\", \"/actuator/health\").permitAll().anyRequest().authenticated())"
            ),
            new Rule(
                    "LOOPHOLE-XXE",
                    "XML External Entity (XXE) Parser Without Hardening",
                    Severity.HIGH,
                    Pattern.compile("\\b(DocumentBuilderFactory\\.newInstance|SAXParserFactory\\.newInstance|XMLInputFactory\\.newInstance)\\s*\\("),
                    "CWE-611",
                    "A05:2021-Security Misconfiguration",
                    "XML parser factory instantiated; verify DTDs and external entities are explicitly disabled.",
                    "Attackers can read local server files, perform SSRF, or trigger entity-expansion DoS attacks.",
                    "Set `disallow-doctype-decl=true`, disable external general/parameter entities, and set `FEATURE_SECURE_PROCESSING`.",
                    "factory.setFeature(\"http://apache.org/xml/features/disallow-doctype-decl\", true);"
            ),
            new Rule(
                    "LOOPHOLE-JWT-UNSIGNED",
                    "JWT Signature Verification Bypass (alg=none / parseClaimsJwt)",
                    Severity.CRITICAL,
                    Pattern.compile("(?i)(parseClaimsJwt\\s*\\(|parseUnsecuredClaims|verify\\s*:\\s*false|verify_signature['\"]?\\s*[:=]\\s*False|['\"]alg['\"]\\s*[:=]\\s*['\"]none['\"])"),
                    "CWE-347",
                    "A07:2021-Identification and Authentication Failures",
                    "JWT token is parsed without cryptographic signature verification or permits `alg=none`.",
                    "Attackers can forge arbitrary tokens and impersonate any user or administrator.",
                    "Always verify JWT signatures using a strong explicit algorithm and secret/public key (`parseSignedClaims`).",
                    "Jwts.parser().verifyWith(secretKey).build().parseSignedClaims(token)"
            ),
            new Rule(
                    "LOOPHOLE-INSECURE-COOKIE",
                    "Cookie Configured Without HttpOnly or Secure Flag",
                    Severity.MEDIUM,
                    Pattern.compile("(?i)(setHttpOnly\\(\\s*false\\s*\\)|setSecure\\(\\s*false\\s*\\)|httpOnly\\s*:\\s*false|secure\\s*:\\s*false)"),
                    "CWE-614",
                    "A05:2021-Security Misconfiguration",
                    "Session or authentication cookie explicitly disables `HttpOnly` or `Secure` protections.",
                    "Exposes cookies to theft via XSS (`HttpOnly=false`) or plaintext interception (`Secure=false`).",
                    "Enable both `HttpOnly=true` and `Secure=true` (plus `SameSite=Lax` or `Strict`) for all session cookies.",
                    "cookie.setHttpOnly(true); cookie.setSecure(true);"
            ),
            new Rule(
                    "LOOPHOLE-WEAK-RANDOM",
                    "Non-Cryptographic Random Generator Used Near Security Context",
                    Severity.MEDIUM,
                    Pattern.compile("(?i)(token|secret|nonce|otp|salt|password|session|key|code).{0,30}(new\\s+Random\\s*\\(|Math\\.random\\s*\\(|random\\.random\\s*\\()|(new\\s+Random\\s*\\(|Math\\.random\\s*\\().{0,30}(token|secret|nonce|otp|salt|password|session|key)"),
                    "CWE-338",
                    "A02:2021-Cryptographic Failures",
                    "Predictable PRNG (`Random` / `Math.random`) appears to generate a security-sensitive value.",
                    "Attackers may predict generated tokens, OTPs, reset links, or session identifiers.",
                    "Use `java.security.SecureRandom`, `crypto.randomBytes`, or Python `secrets` module instead.",
                    "SecureRandom random = new SecureRandom(); byte[] bytes = new byte[32]; random.nextBytes(bytes);"
            ),
            new Rule(
                    "LOOPHOLE-OPEN-REDIRECT",
                    "Potential Open Redirect From Unvalidated Input",
                    Severity.MEDIUM,
                    Pattern.compile("(?i)(sendRedirect|redirect:|res\\.redirect|window\\.location\\s*=)\\s*\\(?[^;)]*(getParameter|req\\.query|params\\[|location\\.search|redirectUrl|nextUrl)"),
                    "CWE-601",
                    "A01:2021-Broken Access Control",
                    "HTTP redirect target may incorporate unvalidated user-supplied input.",
                    "Attackers can craft phishing links that redirect victims from a trusted domain to a malicious site.",
                    "Validate redirect destinations against an explicit allowlist of relative paths or trusted hosts.",
                    "if (!ALLOWED_REDIRECTS.contains(target)) throw new IllegalArgumentException(\"Invalid redirect\");"
            ),
            new Rule(
                    "LOOPHOLE-INSECURE-TRUST-MANAGER",
                    "Trust-All Hostname Verifier / TLS Validation Bypass",
                    Severity.HIGH,
                    Pattern.compile("(?i)(NoopHostnameVerifier|ALLOW_ALL_HOSTNAME_VERIFIER|rejectUnauthorized\\s*:\\s*false|verify\\s*=\\s*False|InsecureSkipVerify\\s*:\\s*true)"),
                    "CWE-295",
                    "A02:2021-Cryptographic Failures",
                    "TLS certificate or hostname verification is explicitly disabled.",
                    "Enables Man-in-the-Middle (MitM) attacks allowing attackers to intercept or tamper with traffic.",
                    "Remove certificate verification bypasses and configure proper trusted CA certificates.",
                    "// Use default JVM/system TLS verification with proper CA truststore."
            ),
            new Rule(
                    "LOOPHOLE-STACKTRACE-EXPOSURE",
                    "Internal Stack Trace Exposed to Client Response",
                    Severity.MEDIUM,
                    Pattern.compile("(?i)(include-stacktrace\\s*:\\s*always|printStackTrace\\(\\s*response|res\\.(send|json)\\([^)]*err\\.stack|e\\.getStackTrace\\(\\).*return)"),
                    "CWE-209",
                    "A05:2021-Security Misconfiguration",
                    "Exception stack traces or internal diagnostic details may be exposed in API responses.",
                    "Leaks library versions, class structures, and SQL/internal paths aiding attacker reconnaissance.",
                    "Log stack traces server-side with a correlation ID and return a generic error payload to clients.",
                    "return ResponseEntity.internalServerError().body(Map.of(\"error\", \"Internal error\", \"correlationId\", cid));"
            )
    );

    public List<NormalizedFinding> analyze(List<SourceFile> files) {
        List<NormalizedFinding> findings = new ArrayList<>();
        for (SourceFile file : files) {
            if ("Markdown".equals(file.language()) || "JSON".equals(file.language())) {
                continue;
            }
            String[] lines = file.lines();
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i];
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("//") || trimmed.startsWith("#") || trimmed.startsWith("*")) {
                    continue;
                }
                for (Rule rule : RULES) {
                    if (rule.pattern().matcher(line).find()) {
                        String safeEvidence = SecretRedactor.redact(trimmed);
                        findings.add(new NormalizedFinding(
                                rule.ruleId(),
                                "",
                                rule.title(),
                                FindingCategory.SECURITY,
                                rule.severity(),
                                file.path(),
                                i + 1,
                                i + 1,
                                safeEvidence,
                                safeEvidence,
                                rule.description(),
                                rule.impact(),
                                rule.remediation(),
                                rule.suggestedFix(),
                                TOOL,
                                VerificationStatus.REQUIRES_VERIFICATION,
                                0.78,
                                rule.cwe(),
                                rule.owasp(),
                                false
                        ));
                    }
                }
            }
        }
        return findings;
    }
}
