package com.codeguard.analysis;

import com.codeguard.analysis.AnalysisModels.NormalizedFinding;
import com.codeguard.common.Enums.Severity;
import com.codeguard.common.Enums.VerificationStatus;
import com.codeguard.common.HashUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class FindingDeduplicator {

    public String computeFingerprint(String repositoryKey, NormalizedFinding finding) {
        String normalizedTitle = finding.title() == null
                ? ""
                : finding.title().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
        String rulePart = (finding.ruleId() != null && !finding.ruleId().isBlank())
                ? finding.ruleId().toLowerCase(Locale.ROOT)
                : normalizedTitle;
        String raw = String.join("|",
                repositoryKey == null ? "default" : repositoryKey,
                finding.filePath() == null ? "" : finding.filePath().replace('\\', '/'),
                String.valueOf(finding.startLine()),
                rulePart
        );
        return HashUtils.sha256(raw);
    }

    public List<NormalizedFinding> deduplicate(String repositoryKey, List<NormalizedFinding> rawFindings) {
        Map<String, NormalizedFinding> bestByFingerprint = new LinkedHashMap<>();
        for (NormalizedFinding finding : rawFindings) {
            String fp = (finding.fingerprint() != null && !finding.fingerprint().isBlank())
                    ? finding.fingerprint()
                    : computeFingerprint(repositoryKey, finding);

            NormalizedFinding withFp = new NormalizedFinding(
                    finding.ruleId(),
                    fp,
                    finding.title(),
                    finding.category(),
                    finding.severity(),
                    finding.filePath(),
                    finding.startLine(),
                    finding.endLine(),
                    finding.evidence(),
                    finding.codeSnippet(),
                    finding.description(),
                    finding.impact(),
                    finding.remediation(),
                    finding.suggestedFix(),
                    finding.toolSource(),
                    finding.verificationStatus(),
                    finding.confidence(),
                    finding.cweId(),
                    finding.owaspCategory(),
                    finding.aiGenerated()
            );

            NormalizedFinding existing = bestByFingerprint.get(fp);
            if (existing == null || isHigherPriority(withFp, existing)) {
                bestByFingerprint.put(fp, withFp);
            }
        }

        List<NormalizedFinding> result = new ArrayList<>(bestByFingerprint.values());
        result.sort(Comparator
                .comparingInt((NormalizedFinding f) -> severityRank(f.severity()))
                .thenComparingInt(f -> verificationRank(f.verificationStatus()))
                .thenComparing(f -> f.filePath() == null ? "" : f.filePath())
                .thenComparingInt(NormalizedFinding::startLine));
        return result;
    }

    private boolean isHigherPriority(NormalizedFinding candidate, NormalizedFinding existing) {
        int vDiff = Integer.compare(verificationRank(candidate.verificationStatus()), verificationRank(existing.verificationStatus()));
        if (vDiff != 0) {
            return vDiff < 0;
        }
        int sDiff = Integer.compare(severityRank(candidate.severity()), severityRank(existing.severity()));
        if (sDiff != 0) {
            return sDiff < 0;
        }
        // Prefer deterministic findings over AI-generated when equal
        return !candidate.aiGenerated() && existing.aiGenerated();
    }

    private int severityRank(Severity severity) {
        if (severity == null) return 99;
        return switch (severity) {
            case CRITICAL -> 1;
            case HIGH -> 2;
            case MEDIUM -> 3;
            case LOW -> 4;
            case INFO -> 5;
        };
    }

    private int verificationRank(VerificationStatus status) {
        if (status == null) return 99;
        return switch (status) {
            case CONFIRMED -> 1;
            case PROBABLE -> 2;
            case REQUIRES_VERIFICATION -> 3;
            case INFORMATIONAL -> 4;
            case SUPPRESSED -> 5;
            case FALSE_POSITIVE -> 6;
        };
    }
}
