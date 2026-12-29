package com.codeguard.analysis;

import com.codeguard.common.Enums.FindingCategory;
import com.codeguard.common.Enums.Severity;
import com.codeguard.common.Enums.ToolStatus;
import com.codeguard.common.Enums.VerificationStatus;

import java.util.List;
import java.util.Map;

public final class AnalysisModels {

    private AnalysisModels() {}

    public record SourceFile(
            String path,
            String content,
            String language,
            int lineCount
    ) {
        public String[] lines() {
            return content == null ? new String[0] : content.split("\\R", -1);
        }

        public String snippet(int startLine, int endLine) {
            String[] allLines = lines();
            if (allLines.length == 0) {
                return "";
            }
            int safeStart = Math.max(1, Math.min(startLine, allLines.length));
            int safeEnd = Math.max(safeStart, Math.min(endLine, allLines.length));
            StringBuilder sb = new StringBuilder();
            for (int i = safeStart - 1; i < safeEnd; i++) {
                if (i > safeStart - 1) {
                    sb.append('\n');
                }
                sb.append(allLines[i]);
            }
            return sb.toString();
        }
    }

    public record NormalizedFinding(
            String ruleId,
            String fingerprint,
            String title,
            FindingCategory category,
            Severity severity,
            String filePath,
            int startLine,
            int endLine,
            String evidence,
            String codeSnippet,
            String description,
            String impact,
            String remediation,
            String suggestedFix,
            String toolSource,
            VerificationStatus verificationStatus,
            Double confidence,
            String cweId,
            String owaspCategory,
            boolean aiGenerated
    ) {}

    public record ToolExecutionReport(
            String toolName,
            String language,
            ToolStatus status,
            int findingsCount,
            long durationMs,
            String versionInfo,
            String details
    ) {}

    public record ExtractedDependency(
            String sourceModule,
            String targetModule,
            String dependencyType,
            boolean isCircular,
            boolean isViolation,
            String violationNote
    ) {}

    public record ExtractedTestGap(
            String filePath,
            String symbolName,
            String gapType,
            Severity riskLevel,
            String description,
            String suggestedTest
    ) {}

    public record ExtractedRiskScenario(
            String scenario,
            String affectedComponent,
            Severity severity,
            String evidence,
            String potentialImpact,
            String mitigation,
            String verificationStatus
    ) {}

    public record ExtractedChunk(
            String filePath,
            String symbolName,
            String chunkType,
            int startLine,
            int endLine,
            String content,
            String language,
            String contentHash
    ) {}

    public record DebtModuleMetric(
            String moduleName,
            int complexityScore,
            int duplicationCount,
            double maintainabilityIdx,
            int issueCount,
            double estimatedHours
    ) {}

    public record AnalysisBundle(
            List<SourceFile> files,
            List<NormalizedFinding> findings,
            List<ToolExecutionReport> toolReports,
            List<ExtractedDependency> dependencies,
            List<ExtractedTestGap> testGaps,
            List<ExtractedRiskScenario> riskScenarios,
            List<ExtractedChunk> chunks,
            Map<String, Integer> languagesDetected,
            List<DebtModuleMetric> debtModules,
            String aiProviderUsed,
            String aiStatus
    ) {}
}
