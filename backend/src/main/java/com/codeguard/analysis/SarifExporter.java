package com.codeguard.analysis;

import com.codeguard.common.Enums.Severity;
import com.codeguard.common.SecretRedactor;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Exports CodeGuard analysis findings in valid SARIF 2.1.0 JSON format.
 */
@Component
public class SarifExporter {
    public static final String SARIF_SCHEMA =
            "https://raw.githubusercontent.com/oasis-tcs/sarif-spec/master/Schemata/sarif-schema-2.1.0.json";
    public static final String SARIF_VERSION = "2.1.0";
    public static final String TOOL_NAME = "CodeGuard AI";
    public static final String TOOL_VERSION = "1.0.0";

    private final ObjectMapper objectMapper;

    public SarifExporter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public record SarifFinding(
            String ruleId,
            String fingerprint,
            String title,
            String category,
            Severity severity,
            String filePath,
            int startLine,
            int endLine,
            String message,
            String codeSnippet,
            String remediation,
            String toolSource,
            String verificationStatus,
            Double confidence,
            String cweId,
            String owaspCategory,
            String status,
            boolean aiGenerated
    ) {}

    public String export(UUID reviewId, String repoName, List<SarifFinding> findings) {
        List<SarifFinding> safeFindings = findings == null ? List.of() : findings;

        Map<String, Integer> ruleIndexMap = new LinkedHashMap<>();
        List<Map<String, Object>> rules = new ArrayList<>();
        List<Map<String, Object>> results = new ArrayList<>();

        for (SarifFinding f : safeFindings) {
            String ruleId = (f.ruleId() == null || f.ruleId().isBlank()) ? "CODEGUARD-GENERAL" : f.ruleId();
            int ruleIndex = ruleIndexMap.computeIfAbsent(ruleId, id -> {
                int idx = rules.size();
                rules.add(buildRule(id, f));
                return idx;
            });
            results.add(buildResult(ruleId, ruleIndex, f));
        }

        Map<String, Object> driver = new LinkedHashMap<>();
        driver.put("name", TOOL_NAME);
        driver.put("version", TOOL_VERSION);
        driver.put("informationUri", "https://codeguard.ai");
        driver.put("rules", rules);

        Map<String, Object> tool = new LinkedHashMap<>();
        tool.put("driver", driver);

        Map<String, Object> runProperties = new LinkedHashMap<>();
        if (reviewId != null) {
            runProperties.put("reviewId", reviewId.toString());
        }
        if (repoName != null && !repoName.isBlank()) {
            runProperties.put("repositoryName", repoName);
        }

        Map<String, Object> run = new LinkedHashMap<>();
        run.put("tool", tool);
        run.put("results", results);
        if (!runProperties.isEmpty()) {
            run.put("properties", runProperties);
        }

        Map<String, Object> sarif = new LinkedHashMap<>();
        sarif.put("$schema", SARIF_SCHEMA);
        sarif.put("version", SARIF_VERSION);
        sarif.put("runs", List.of(run));

        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(sarif);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize SARIF 2.1.0 report", e);
        }
    }

    private Map<String, Object> buildRule(String ruleId, SarifFinding f) {
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("id", ruleId);
        String name = redactOrEmpty(f.title());
        if (!name.isBlank()) {
            rule.put("name", name);
            rule.put("shortDescription", Map.of("text", name));
        }
        String fullDesc = redactOrEmpty(f.message());
        if (!fullDesc.isBlank()) {
            rule.put("fullDescription", Map.of("text", fullDesc));
        }
        String remediation = redactOrEmpty(f.remediation());
        if (!remediation.isBlank()) {
            rule.put("help", Map.of("text", remediation));
        }
        rule.put("defaultConfiguration", Map.of("level", mapSeverityToLevel(f.severity())));

        Map<String, Object> props = new LinkedHashMap<>();
        if (f.category() != null) props.put("category", f.category());
        if (f.cweId() != null && !f.cweId().isBlank()) props.put("cwe", f.cweId());
        if (f.owaspCategory() != null && !f.owaspCategory().isBlank()) props.put("owasp", f.owaspCategory());
        if (!props.isEmpty()) {
            rule.put("properties", props);
        }
        return rule;
    }

    private Map<String, Object> buildResult(String ruleId, int ruleIndex, SarifFinding f) {
        int startLine = Math.max(1, f.startLine());
        int endLine = Math.max(startLine, f.endLine());

        String rawUri = f.filePath() == null ? "" : f.filePath().replace('\\', '/');
        if (rawUri.startsWith("./")) {
            rawUri = rawUri.substring(2);
        } else if (rawUri.startsWith("/")) {
            rawUri = rawUri.substring(1);
        }

        Map<String, Object> region = new LinkedHashMap<>();
        region.put("startLine", startLine);
        region.put("endLine", endLine);
        String snippet = redactOrEmpty(f.codeSnippet());
        if (!snippet.isBlank()) {
            region.put("snippet", Map.of("text", snippet));
        }

        Map<String, Object> physicalLocation = new LinkedHashMap<>();
        physicalLocation.put("artifactLocation", Map.of("uri", rawUri));
        physicalLocation.put("region", region);

        String messageText = redactOrEmpty(f.message());
        if (messageText.isBlank()) {
            messageText = redactOrEmpty(f.title());
        }

        String fingerprint = redactOrEmpty(f.fingerprint());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ruleId", ruleId);
        result.put("ruleIndex", ruleIndex);
        result.put("level", mapSeverityToLevel(f.severity()));
        result.put("message", Map.of("text", messageText));
        result.put("locations", List.of(Map.of("physicalLocation", physicalLocation)));
        if (!fingerprint.isBlank()) {
            result.put("fingerprints", Map.of("codeguard/v1", fingerprint));
            result.put("partialFingerprints", Map.of("primaryLocationLineHash", fingerprint));
        }

        Map<String, Object> props = new LinkedHashMap<>();
        if (f.severity() != null) props.put("severity", f.severity().name());
        if (f.category() != null) props.put("category", f.category());
        if (f.toolSource() != null) props.put("toolSource", f.toolSource());
        if (f.verificationStatus() != null) props.put("verificationStatus", f.verificationStatus());
        if (f.confidence() != null) props.put("confidence", f.confidence());
        if (f.cweId() != null && !f.cweId().isBlank()) props.put("cweId", f.cweId());
        if (f.owaspCategory() != null && !f.owaspCategory().isBlank()) props.put("owaspCategory", f.owaspCategory());
        if (f.status() != null) props.put("status", f.status());
        props.put("aiGenerated", f.aiGenerated());
        result.put("properties", props);

        return result;
    }

    public static String mapSeverityToLevel(Severity severity) {
        if (severity == null) return "note";
        return switch (severity) {
            case CRITICAL, HIGH -> "error";
            case MEDIUM -> "warning";
            case LOW, INFO -> "note";
        };
    }

    private String redactOrEmpty(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return SecretRedactor.redact(value);
    }
}
