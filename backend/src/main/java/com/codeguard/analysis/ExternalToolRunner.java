package com.codeguard.analysis;

import com.codeguard.analysis.AnalysisModels.NormalizedFinding;
import com.codeguard.analysis.AnalysisModels.SourceFile;
import com.codeguard.analysis.AnalysisModels.ToolExecutionReport;
import com.codeguard.common.Enums.FindingCategory;
import com.codeguard.common.Enums.Severity;
import com.codeguard.common.Enums.ToolStatus;
import com.codeguard.common.Enums.VerificationStatus;
import com.codeguard.common.SecretRedactor;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Safely probes and executes optional external CLI analyzers (semgrep, gitleaks, ruff, bandit).
 * Never fakes execution: unavailable tools are honestly reported as UNAVAILABLE.
 */
@Component
public class ExternalToolRunner {

    private static final Logger log = LoggerFactory.getLogger(ExternalToolRunner.class);
    private static final int PROBE_TIMEOUT_SECONDS = 3;
    private static final int RUN_TIMEOUT_SECONDS = 25;
    private static final int MAX_STDOUT_CHARS = 512_000;
    private static final int MAX_STDERR_CHARS = 64_000;
    private static final int STREAM_JOIN_TIMEOUT_MS = 2_000;

    private static final Set<String> SENSITIVE_ENV_VARS = Set.of(
            "JWT_SECRET",
            "DB_PASSWORD",
            "OPENAI_API_KEY",
            "GITHUB_CLIENT_SECRET",
            "GITHUB_WEBHOOK_SECRET",
            "REDIS_PASSWORD"
    );

    private final ObjectMapper objectMapper;

    public ExternalToolRunner(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public record ExternalRunResult(
            List<NormalizedFinding> findings,
            List<ToolExecutionReport> reports
    ) {}

    public ExternalRunResult runAvailableTools(Path workspaceDir, List<SourceFile> files) {
        List<NormalizedFinding> findings = new ArrayList<>();
        List<ToolExecutionReport> reports = new ArrayList<>();

        boolean hasPython = files.stream().anyMatch(f -> "Python".equalsIgnoreCase(f.language()));

        reports.add(checkAndRun("semgrep", "Multi", workspaceDir,
                List.of("semgrep", "--version"),
                List.of("semgrep", "scan", "--config", "auto", "--json", "--quiet", "."),
                findings, false));

        reports.add(checkAndRun("gitleaks", "Multi", workspaceDir,
                List.of("gitleaks", "version"),
                List.of("gitleaks", "detect", "--no-git", "--source", ".", "--report-format", "json", "--report-path", "-"),
                findings, false));

        if (hasPython) {
            reports.add(checkAndRun("ruff", "Python", workspaceDir,
                    List.of("ruff", "--version"),
                    List.of("ruff", "check", "--output-format", "json", "."),
                    findings, true));
            reports.add(checkAndRun("bandit", "Python", workspaceDir,
                    List.of("bandit", "--version"),
                    List.of("bandit", "-r", ".", "-f", "json", "-q"),
                    findings, true));
        } else {
            reports.add(new ToolExecutionReport("ruff", "Python", ToolStatus.SKIPPED, 0, 0, null,
                    "Skipped: no Python files detected in target archive"));
            reports.add(new ToolExecutionReport("bandit", "Python", ToolStatus.SKIPPED, 0, 0, null,
                    "Skipped: no Python files detected in target archive"));
        }

        return new ExternalRunResult(findings, reports);
    }

    private ToolExecutionReport checkAndRun(
            String toolName,
            String language,
            Path workspaceDir,
            List<String> versionCommand,
            List<String> runCommand,
            List<NormalizedFinding> findingsSink,
            boolean pythonOnly
    ) {
        long start = System.currentTimeMillis();
        String version = probeVersion(versionCommand);
        if (version == null) {
            return new ToolExecutionReport(
                    toolName,
                    language,
                    ToolStatus.UNAVAILABLE,
                    0,
                    System.currentTimeMillis() - start,
                    null,
                    toolName + " CLI is not installed or not available on PATH"
            );
        }

        if (workspaceDir == null) {
            return new ToolExecutionReport(
                    toolName,
                    language,
                    ToolStatus.SKIPPED,
                    0,
                    System.currentTimeMillis() - start,
                    version,
                    "Skipped: no filesystem workspace provided (snippet mode)"
            );
        }

        try {
            ProcessBuilder pb = new ProcessBuilder(runCommand);
            pb.directory(workspaceDir.toFile());
            pb.redirectErrorStream(false);
            sanitizeEnvironment(pb);
            Process process = pb.start();

            StreamDrainer stdoutDrainer = startDrainer(process.getInputStream(), MAX_STDOUT_CHARS, toolName + "-stdout");
            StreamDrainer stderrDrainer = startDrainer(process.getErrorStream(), MAX_STDERR_CHARS, toolName + "-stderr");

            boolean finished = process.waitFor(RUN_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            long duration = System.currentTimeMillis() - start;

            if (!finished) {
                destroyProcessTree(process);
                stdoutDrainer.interruptAndJoin();
                stderrDrainer.interruptAndJoin();
                return new ToolExecutionReport(toolName, language, ToolStatus.FAILED, 0, duration, version,
                        toolName + " timed out after " + RUN_TIMEOUT_SECONDS + "s");
            }

            stdoutDrainer.join();
            stderrDrainer.join();
            String stdout = stdoutDrainer.getOutput();
            String stderr = stderrDrainer.getOutput();

            int beforeCount = findingsSink.size();
            parseToolOutput(toolName, stdout, workspaceDir, findingsSink);
            int added = findingsSink.size() - beforeCount;

            int exitCode = process.exitValue();
            if (exitCode != 0 && stdout.isBlank() && !stderr.isBlank()) {
                log.debug("External tool {} exited with code {} and stderr: {}", toolName, exitCode,
                        SecretRedactor.redact(stderr));
                return new ToolExecutionReport(
                        toolName,
                        language,
                        ToolStatus.FAILED,
                        0,
                        duration,
                        version,
                        "Tool exited with code " + exitCode + ": " + truncate(SecretRedactor.redact(stderr.trim()), 200)
                );
            }

            return new ToolExecutionReport(
                    toolName,
                    language,
                    ToolStatus.EXECUTED,
                    added,
                    duration,
                    version,
                    "Executed successfully (exitCode=" + exitCode + ")"
            );
        } catch (Exception e) {
            log.debug("External tool {} execution failed: {}", toolName, e.getMessage());
            return new ToolExecutionReport(
                    toolName,
                    language,
                    ToolStatus.FAILED,
                    0,
                    System.currentTimeMillis() - start,
                    version,
                    "Execution failed: " + e.getMessage()
            );
        }
    }

    private String probeVersion(List<String> command) {
        try {
            ProcessBuilder pb = new ProcessBuilder(command);
            pb.redirectErrorStream(true);
            sanitizeEnvironment(pb);
            Process process = pb.start();
            StreamDrainer outputDrainer = startDrainer(process.getInputStream(), 4_096, "probe-stdout");
            boolean finished = process.waitFor(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!finished) {
                destroyProcessTree(process);
                outputDrainer.interruptAndJoin();
                return null;
            }
            outputDrainer.join();
            String output = outputDrainer.getOutput().trim();
            if (process.exitValue() != 0 && output.isEmpty()) {
                return null;
            }
            String firstLine = output.lines().findFirst().orElse("installed");
            return firstLine.length() > 80 ? firstLine.substring(0, 80) : firstLine;
        } catch (Exception e) {
            return null;
        }
    }

    private void sanitizeEnvironment(ProcessBuilder pb) {
        Map<String, String> env = pb.environment();
        env.keySet().removeIf(key -> key != null && SENSITIVE_ENV_VARS.contains(key.toUpperCase(Locale.ROOT)));
    }

    private void destroyProcessTree(Process process) {
        try {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
        } catch (Exception e) {
            log.debug("Failed destroying descendant processes: {}", e.getMessage());
        }
        process.destroyForcibly();
    }

    private StreamDrainer startDrainer(InputStream stream, int maxChars, String threadName) {
        AtomicReference<String> result = new AtomicReference<>("");
        Thread thread = new Thread(() -> {
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                char[] buf = new char[4096];
                int read;
                while ((read = br.read(buf)) != -1) {
                    if (sb.length() < maxChars) {
                        int toAppend = Math.min(read, maxChars - sb.length());
                        sb.append(buf, 0, toAppend);
                    }
                    // Continue draining to prevent pipe buffer deadlock.
                }
            } catch (IOException ignored) {
                // Stream closed when process terminated.
            } finally {
                result.set(sb.toString());
            }
        }, "cg-tool-" + threadName);
        thread.setDaemon(true);
        thread.start();
        return new StreamDrainer(thread, result);
    }

    private record StreamDrainer(Thread thread, AtomicReference<String> result) {
        void join() {
            try {
                thread.join(STREAM_JOIN_TIMEOUT_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        void interruptAndJoin() {
            thread.interrupt();
            join();
        }

        String getOutput() {
            return result.get();
        }
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }

    private void parseToolOutput(String toolName, String stdout, Path workspaceDir, List<NormalizedFinding> sink) {
        if (stdout == null || stdout.isBlank()) {
            return;
        }
        try {
            JsonNode root = objectMapper.readTree(stdout);
            switch (toolName) {
                case "semgrep" -> parseSemgrep(root, sink);
                case "gitleaks" -> parseGitleaks(root, sink);
                case "ruff" -> parseRuff(root, workspaceDir, sink);
                case "bandit" -> parseBandit(root, workspaceDir, sink);
                default -> { }
            }
        } catch (Exception e) {
            log.debug("Could not parse JSON output from {}: {}", toolName, e.getMessage());
        }
    }

    private void parseSemgrep(JsonNode root, List<NormalizedFinding> sink) {
        JsonNode results = root.path("results");
        if (!results.isArray()) return;
        for (JsonNode r : results) {
            String path = r.path("path").asText("");
            int start = Math.max(1, r.path("start").path("line").asInt(1));
            int end = Math.max(start, r.path("end").path("line").asInt(start));
            String checkId = r.path("check_id").asText("semgrep.rule");
            String message = r.path("extra").path("message").asText("Semgrep finding");
            String sevRaw = r.path("extra").path("severity").asText("WARNING").toUpperCase(Locale.ROOT);
            Severity severity = switch (sevRaw) {
                case "ERROR" -> Severity.HIGH;
                case "WARNING" -> Severity.MEDIUM;
                default -> Severity.LOW;
            };
            String lines = SecretRedactor.redact(r.path("extra").path("lines").asText(""));
            sink.add(new NormalizedFinding(
                    "SEMGREP-" + checkId,
                    null,
                    message.length() > 140 ? message.substring(0, 140) : message,
                    FindingCategory.SECURITY,
                    severity,
                    normalizePath(path),
                    start,
                    end,
                    lines,
                    lines,
                    message,
                    "Reported by Semgrep static security rule " + checkId,
                    "Review and remediate the flagged pattern.",
                    null,
                    "semgrep",
                    VerificationStatus.PROBABLE,
                    0.85,
                    null,
                    null,
                    false
            ));
        }
    }

    private void parseGitleaks(JsonNode root, List<NormalizedFinding> sink) {
        if (!root.isArray()) return;
        for (JsonNode r : root) {
            String file = normalizePath(r.path("File").asText(""));
            int line = Math.max(1, r.path("StartLine").asInt(1));
            String ruleId = r.path("RuleID").asText("gitleaks.secret");
            String desc = r.path("Description").asText("Potential secret detected by Gitleaks");
            sink.add(new NormalizedFinding(
                    "GITLEAKS-" + ruleId,
                    null,
                    desc,
                    FindingCategory.SECRET,
                    Severity.CRITICAL,
                    file,
                    line,
                    line,
                    "[REDACTED BY SECRET SCANNER]",
                    "[REDACTED]",
                    desc + " (value redacted).",
                    "Exposed secrets can lead to unauthorized access.",
                    "Revoke/rotate the credential and move it to environment variables or a secret manager.",
                    null,
                    "gitleaks",
                    VerificationStatus.CONFIRMED,
                    0.95,
                    "CWE-798",
                    "A07:2021-Identification and Authentication Failures",
                    false
            ));
        }
    }

    private void parseRuff(JsonNode root, Path workspaceDir, List<NormalizedFinding> sink) {
        if (!root.isArray()) return;
        for (JsonNode r : root) {
            String code = r.path("code").asText("RUFF");
            String message = r.path("message").asText("Ruff lint issue");
            String file = relativize(r.path("filename").asText(""), workspaceDir);
            int line = Math.max(1, r.path("location").path("row").asInt(1));
            int endLine = Math.max(line, r.path("end_location").path("row").asInt(line));
            sink.add(new NormalizedFinding(
                    "RUFF-" + code,
                    null,
                    code + ": " + message,
                    FindingCategory.MAINTAINABILITY,
                    Severity.LOW,
                    file,
                    line,
                    endLine,
                    message,
                    null,
                    message,
                    "Reduces Python code quality or introduces latent bugs.",
                    "Fix according to Ruff rule " + code + ".",
                    null,
                    "ruff",
                    VerificationStatus.CONFIRMED,
                    0.9,
                    null,
                    null,
                    false
            ));
        }
    }

    private void parseBandit(JsonNode root, Path workspaceDir, List<NormalizedFinding> sink) {
        JsonNode results = root.path("results");
        if (!results.isArray()) return;
        for (JsonNode r : results) {
            String testId = r.path("test_id").asText("B000");
            String text = r.path("issue_text").asText("Bandit security finding");
            String file = relativize(r.path("filename").asText(""), workspaceDir);
            int line = Math.max(1, r.path("line_number").asInt(1));
            Severity sev = switch (r.path("issue_severity").asText("MEDIUM").toUpperCase(Locale.ROOT)) {
                case "HIGH" -> Severity.HIGH;
                case "MEDIUM" -> Severity.MEDIUM;
                default -> Severity.LOW;
            };
            String code = SecretRedactor.redact(r.path("code").asText(""));
            sink.add(new NormalizedFinding(
                    "BANDIT-" + testId,
                    null,
                    testId + ": " + text,
                    FindingCategory.SECURITY,
                    sev,
                    file,
                    line,
                    line,
                    code,
                    code,
                    text,
                    "Potential Python security vulnerability identified by Bandit.",
                    "Review Bandit rule " + testId + " and apply safe alternative.",
                    null,
                    "bandit",
                    VerificationStatus.PROBABLE,
                    0.85,
                    null,
                    null,
                    false
            ));
        }
    }

    private String relativize(String path, Path workspaceDir) {
        String normalized = normalizePath(path);
        if (workspaceDir == null) return normalized;
        String base = normalizePath(workspaceDir.toAbsolutePath().normalize().toString());
        if (normalized.startsWith(base + "/")) {
            return normalized.substring(base.length() + 1);
        }
        return normalized;
    }

    private String normalizePath(String path) {
        String p = path.replace('\\', '/');
        if (p.startsWith("./")) {
            p = p.substring(2);
        }
        return p;
    }
}
