package com.codeguard.analysis;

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
 * Deterministic static analysis rules for Python, JavaScript, TypeScript, and SQL/Flyway migrations.
 */
@Component
public class MultiLanguageAnalyzer {

    private record LineRule(
            String ruleId,
            String title,
            Pattern pattern,
            FindingCategory category,
            Severity severity,
            VerificationStatus verification,
            String cweId,
            String description,
            String impact,
            String remediation
    ) {}

    private static final List<LineRule> PYTHON_RULES = List.of(
            new LineRule("PY-EVAL-EXEC", "Dangerous eval()/exec() Usage",
                    Pattern.compile("\\b(eval|exec)\\s*\\("), FindingCategory.SECURITY, Severity.HIGH,
                    VerificationStatus.CONFIRMED, "CWE-95",
                    "Dynamic code execution via eval() or exec() can execute arbitrary Python code.",
                    "If untrusted data reaches eval/exec, attackers gain remote code execution.",
                    "Replace with ast.literal_eval() for data parsing or explicit dispatch tables."),
            new LineRule("PY-SUBPROCESS-SHELL", "subprocess Invoked with shell=True",
                    Pattern.compile("subprocess\\.(run|Popen|call|check_output|check_call)\\s*\\([^)]*shell\\s*=\\s*True"),
                    FindingCategory.SECURITY, Severity.HIGH, VerificationStatus.CONFIRMED, "CWE-78",
                    "Using shell=True invokes a shell interpreter and exposes command injection risks.",
                    "Untrusted arguments can break out and run arbitrary shell commands.",
                    "Pass command arguments as a list with shell=False."),
            new LineRule("PY-UNSAFE-YAML", "Unsafe yaml.load() Without SafeLoader",
                    Pattern.compile("yaml\\.load\\s*\\((?![^)]*SafeLoader)[^)]*\\)"),
                    FindingCategory.SECURITY, Severity.HIGH, VerificationStatus.CONFIRMED, "CWE-502",
                    "yaml.load() without SafeLoader can instantiate arbitrary Python objects.",
                    "Malformed YAML payloads can trigger remote code execution.",
                    "Use yaml.safe_load() or pass Loader=yaml.SafeLoader."),
            new LineRule("PY-PICKLE-LOAD", "Unsafe pickle Deserialization",
                    Pattern.compile("pickle\\.(loads|load)\\s*\\("),
                    FindingCategory.SECURITY, Severity.HIGH, VerificationStatus.CONFIRMED, "CWE-502",
                    "Unpickling untrusted data can execute arbitrary code.",
                    "Attackers controlling serialized bytes can compromise the host.",
                    "Use JSON or another safe serialization format for untrusted inputs."),
            new LineRule("PY-BARE-EXCEPT", "Bare except Clause Catches All Exceptions",
                    Pattern.compile("^\\s*except\\s*:"),
                    FindingCategory.RELIABILITY, Severity.MEDIUM, VerificationStatus.CONFIRMED, null,
                    "A bare except catches SystemExit, KeyboardInterrupt, and programming errors indiscriminately.",
                    "Hides bugs and makes graceful shutdown harder.",
                    "Catch specific exception types such as except ValueError as exc:"),
            new LineRule("PY-INSECURE-HTTP", "Hardcoded Insecure HTTP / localhost Endpoint",
                    Pattern.compile("['\"]http://(localhost|127\\.0\\.0\\.1|[^'\"\\s]+)['\"]"),
                    FindingCategory.MAINTAINABILITY, Severity.LOW, VerificationStatus.PROBABLE, "CWE-319",
                    "A hardcoded http:// or localhost URL was found in Python source.",
                    "Traffic over plain HTTP lacks encryption and hardcoded hosts break environment portability.",
                    "Use HTTPS endpoints loaded from environment variables.")
    );

    private static final List<LineRule> JS_TS_RULES = List.of(
            new LineRule("JSTS-EVAL", "Dangerous Dynamic Code Execution (eval / new Function)",
                    Pattern.compile("\\b(eval\\s*\\(|new\\s+Function\\s*\\()"),
                    FindingCategory.SECURITY, Severity.HIGH, VerificationStatus.CONFIRMED, "CWE-95",
                    "Dynamic evaluation executes arbitrary JavaScript code.",
                    "Untrusted input passed to eval/Function enables XSS or server-side RCE.",
                    "Replace dynamic code execution with safe parsing (JSON.parse) or structured logic."),
            new LineRule("JSTS-DANGEROUS-HTML", "React dangerouslySetInnerHTML Usage",
                    Pattern.compile("dangerouslySetInnerHTML"),
                    FindingCategory.SECURITY, Severity.HIGH, VerificationStatus.PROBABLE, "CWE-79",
                    "Direct HTML injection bypasses React's built-in XSS escaping.",
                    "Unsanitized HTML strings can execute malicious scripts in users' browsers.",
                    "Sanitize content with DOMPurify before rendering or use declarative JSX."),
            new LineRule("JSTS-INNER-HTML", "Direct innerHTML / outerHTML Assignment",
                    Pattern.compile("\\.(innerHTML|outerHTML)\\s*="),
                    FindingCategory.SECURITY, Severity.HIGH, VerificationStatus.PROBABLE, "CWE-79",
                    "Assigning raw strings to innerHTML/outerHTML introduces XSS risk.",
                    "Arbitrary script injection if the assigned string contains user data.",
                    "Use textContent or sanitize HTML strictly with DOMPurify."),
            new LineRule("JSTS-EMPTY-CATCH", "Empty catch Block",
                    Pattern.compile("catch\\s*(\\([^)]*\\))?\\s*\\{\\s*\\}"),
                    FindingCategory.RELIABILITY, Severity.MEDIUM, VerificationStatus.CONFIRMED, null,
                    "An empty catch block silently swallows runtime errors.",
                    "Failures become invisible and difficult to troubleshoot.",
                    "Log the error or handle/rethrow it appropriately."),
            new LineRule("JSTS-CONSOLE-LOG", "Debug console.log Statement",
                    Pattern.compile("\\bconsole\\.log\\s*\\("),
                    FindingCategory.OBSERVABILITY, Severity.INFO, VerificationStatus.CONFIRMED, null,
                    "console.log statement left in application code.",
                    "Noisy logs may expose sensitive runtime values in browser consoles or stdout.",
                    "Remove debug logs or route messages through a structured logger."),
            new LineRule("JSTS-INSECURE-HTTP", "Hardcoded Insecure HTTP / localhost URL",
                    Pattern.compile("['\"`]http://(localhost|127\\.0\\.0\\.1|[^'\"`\\s]+)['\"`]"),
                    FindingCategory.MAINTAINABILITY, Severity.LOW, VerificationStatus.PROBABLE, "CWE-319",
                    "Hardcoded http:// or localhost endpoint found in source code.",
                    "Plain HTTP traffic is unencrypted and hardcoded URLs fail across environments.",
                    "Use environment variables (e.g., import.meta.env / process.env) and HTTPS."),
            new LineRule("JSTS-TODO-FIXME", "Unresolved TODO/FIXME/HACK Marker",
                    Pattern.compile("//.*\\b(TODO|FIXME|HACK)\\b"),
                    FindingCategory.MAINTAINABILITY, Severity.INFO, VerificationStatus.INFORMATIONAL, null,
                    "Deferred engineering work or workaround marker detected.",
                    "Unresolved TODO/FIXME items accumulate technical debt over time.",
                    "Track in your issue tracker and resolve or remove stale markers.")
    );

    private static final List<LineRule> SQL_RULES = List.of(
            new LineRule("SQL-DESTRUCTIVE-DROP", "Destructive DROP TABLE / DATABASE / TRUNCATE",
                    Pattern.compile("(?i)\\b(DROP\\s+(TABLE|DATABASE|SCHEMA)|TRUNCATE\\s+TABLE)\\b"),
                    FindingCategory.DATABASE, Severity.HIGH, VerificationStatus.PROBABLE, null,
                    "Destructive DDL statement permanently removes tables or data.",
                    "Running this in production without backups or staged rollout causes irreversible data loss.",
                    "Ensure backups exist, verify migration ordering, and use phased deprecation where appropriate."),
            new LineRule("SQL-DESTRUCTIVE-ALTER-DROP", "Destructive ALTER TABLE ... DROP COLUMN",
                    Pattern.compile("(?i)\\bALTER\\s+TABLE\\s+\\S+\\s+DROP\\s+(COLUMN\\s+)?\\S+"),
                    FindingCategory.DATABASE, Severity.MEDIUM, VerificationStatus.PROBABLE, null,
                    "Dropping a column can break running application instances during rolling deployments.",
                    "Causes SQL errors and potential API downtime if older code still references the column.",
                    "Use expand-and-contract migrations: stop reading/writing the column before dropping it."),
            new LineRule("SQL-DELETE-NO-WHERE", "DELETE Statement Without WHERE Clause",
                    Pattern.compile("(?i)^\\s*DELETE\\s+FROM\\s+[a-zA-Z0-9_.\"]+\\s*;\\s*$"),
                    FindingCategory.DATABASE, Severity.HIGH, VerificationStatus.PROBABLE, null,
                    "DELETE statement lacks a WHERE clause and will delete every row in the table.",
                    "Unintended full-table deletion can cause severe data loss and outage.",
                    "Add an explicit WHERE clause or document clearly if full purge is intentional."),
            new LineRule("SQL-UPDATE-NO-WHERE", "UPDATE Statement Without WHERE Clause",
                    Pattern.compile("(?i)^\\s*UPDATE\\s+[a-zA-Z0-9_.\"]+\\s+SET\\s+(?!.*\\bWHERE\\b).*;\\s*$"),
                    FindingCategory.DATABASE, Severity.MEDIUM, VerificationStatus.PROBABLE, null,
                    "UPDATE statement appears to modify all rows without a WHERE clause.",
                    "May overwrite unintended records across the entire table.",
                    "Add a restrictive WHERE predicate to scope the update."),
            new LineRule("SQL-SELECT-STAR", "SELECT * Query Detected",
                    Pattern.compile("(?i)\\bSELECT\\s+\\*\\s+FROM\\b"),
                    FindingCategory.PERFORMANCE, Severity.LOW, VerificationStatus.INFORMATIONAL, null,
                    "SELECT * retrieves all columns rather than only required fields.",
                    "Increases network egress, memory overhead, and sensitivity to schema changes.",
                    "Explicitly list the required column names.")
    );

    public List<NormalizedFinding> analyze(List<SourceFile> files) {
        List<NormalizedFinding> findings = new ArrayList<>();
        for (SourceFile file : files) {
            List<LineRule> rules = switch (file.language()) {
                case "Python" -> PYTHON_RULES;
                case "JavaScript", "TypeScript" -> JS_TS_RULES;
                case "SQL" -> SQL_RULES;
                default -> List.of();
            };
            if (rules.isEmpty()) {
                continue;
            }
            applyRules(file, rules, findings);
        }
        return findings;
    }

    private void applyRules(SourceFile file, List<LineRule> rules, List<NormalizedFinding> sink) {
        String[] lines = file.lines();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.isBlank() || line.length() > 2000) {
                continue;
            }
            int lineNumber = i + 1;
            String trimmed = line.trim();
            for (LineRule rule : rules) {
                if (rule.pattern().matcher(line).find()) {
                    String redacted = SecretRedactor.redact(trimmed);
                    sink.add(new NormalizedFinding(
                            rule.ruleId(),
                            null,
                            rule.title(),
                            rule.category(),
                            rule.severity(),
                            file.path(),
                            lineNumber,
                            lineNumber,
                            redacted,
                            redacted,
                            rule.description(),
                            rule.impact(),
                            rule.remediation(),
                            null,
                            "codeguard-multilang-analyzer",
                            rule.verification(),
                            0.82,
                            rule.cweId(),
                            null,
                            false
                    ));
                }
            }
        }
    }
}
