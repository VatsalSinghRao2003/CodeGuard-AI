package com.codeguard.analysis;

import com.codeguard.ai.AiReviewService;
import com.codeguard.ai.AiReviewService.AiReviewResult;
import com.codeguard.analysis.AnalysisModels.AnalysisBundle;
import com.codeguard.analysis.AnalysisModels.DebtModuleMetric;
import com.codeguard.analysis.AnalysisModels.ExtractedChunk;
import com.codeguard.analysis.AnalysisModels.ExtractedDependency;
import com.codeguard.analysis.AnalysisModels.ExtractedRiskScenario;
import com.codeguard.analysis.AnalysisModels.ExtractedTestGap;
import com.codeguard.analysis.AnalysisModels.NormalizedFinding;
import com.codeguard.analysis.AnalysisModels.SourceFile;
import com.codeguard.analysis.AnalysisModels.ToolExecutionReport;
import com.codeguard.architecture.ArchitectureAnalyzer;
import com.codeguard.architecture.ArchitectureAnalyzer.ArchitectureResult;
import com.codeguard.common.Enums.ToolStatus;
import com.codeguard.common.HashUtils;
import com.codeguard.common.SecretRedactor;
import com.codeguard.productionrisk.ProductionRiskAnalyzer;
import com.codeguard.security.BackdoorAndMalwareAnalyzer;
import com.codeguard.security.OwaspSecurityAnalyzer;
import com.codeguard.security.SecretScanner;
import com.codeguard.security.SecurityLoopholeAnalyzer;
import com.codeguard.testing.TestGapAnalyzer;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * End-to-end orchestration pipeline combining deterministic AST/regex analyzers,
 * security scanning, optional external CLI tools, architecture/risk/testing engines,
 * optional AI review, and SHA-256 finding deduplication.
 */
@Service
public class CodeAnalysisPipeline {

    private final JavaAstAnalyzer javaAstAnalyzer;
    private final MultiLanguageAnalyzer multiLanguageAnalyzer;
    private final SecretScanner secretScanner;
    private final OwaspSecurityAnalyzer owaspSecurityAnalyzer;
    private final BackdoorAndMalwareAnalyzer backdoorAnalyzer;
    private final SecurityLoopholeAnalyzer loopholeAnalyzer;
    private final OptimizationAnalyzer optimizationAnalyzer;
    private final ExternalToolRunner externalToolRunner;
    private final ArchitectureAnalyzer architectureAnalyzer;
    private final ProductionRiskAnalyzer productionRiskAnalyzer;
    private final TestGapAnalyzer testGapAnalyzer;
    private final AiReviewService aiReviewService;
    private final FindingDeduplicator findingDeduplicator;

    public CodeAnalysisPipeline(
            JavaAstAnalyzer javaAstAnalyzer,
            MultiLanguageAnalyzer multiLanguageAnalyzer,
            SecretScanner secretScanner,
            OwaspSecurityAnalyzer owaspSecurityAnalyzer,
            BackdoorAndMalwareAnalyzer backdoorAnalyzer,
            SecurityLoopholeAnalyzer loopholeAnalyzer,
            OptimizationAnalyzer optimizationAnalyzer,
            ExternalToolRunner externalToolRunner,
            ArchitectureAnalyzer architectureAnalyzer,
            ProductionRiskAnalyzer productionRiskAnalyzer,
            TestGapAnalyzer testGapAnalyzer,
            AiReviewService aiReviewService,
            FindingDeduplicator findingDeduplicator
    ) {
        this.javaAstAnalyzer = javaAstAnalyzer;
        this.multiLanguageAnalyzer = multiLanguageAnalyzer;
        this.secretScanner = secretScanner;
        this.owaspSecurityAnalyzer = owaspSecurityAnalyzer;
        this.backdoorAnalyzer = backdoorAnalyzer;
        this.loopholeAnalyzer = loopholeAnalyzer;
        this.optimizationAnalyzer = optimizationAnalyzer;
        this.externalToolRunner = externalToolRunner;
        this.architectureAnalyzer = architectureAnalyzer;
        this.productionRiskAnalyzer = productionRiskAnalyzer;
        this.testGapAnalyzer = testGapAnalyzer;
        this.aiReviewService = aiReviewService;
        this.findingDeduplicator = findingDeduplicator;
    }

    public AnalysisBundle run(String repositoryKey, List<SourceFile> files, Path workspaceDir) {
        List<NormalizedFinding> allFindings = new ArrayList<>();
        List<ToolExecutionReport> toolReports = new ArrayList<>();
        List<ExtractedChunk> allChunks = new ArrayList<>();
        List<DebtModuleMetric> debtModules = new ArrayList<>();

        Map<String, Integer> languagesDetected = countLanguages(files);

        // 1. Java AST Analyzer (JavaParser 3.26.4)
        long t0 = System.currentTimeMillis();
        JavaAstAnalyzer.JavaAstResult javaResult = javaAstAnalyzer.analyze(files);
        allFindings.addAll(javaResult.findings());
        allChunks.addAll(javaResult.chunks());
        debtModules.addAll(javaResult.debtMetrics());
        toolReports.add(new ToolExecutionReport(
                "javaparser-ast",
                "Java",
                javaResult.parsedFilesCount() > 0 ? ToolStatus.EXECUTED : ToolStatus.SKIPPED,
                javaResult.findings().size(),
                System.currentTimeMillis() - t0,
                "3.26.4",
                javaResult.parsedFilesCount() > 0
                        ? "Parsed " + javaResult.parsedFilesCount() + " Java file(s) (" + javaResult.parseErrorsCount() + " parse error(s))."
                        : "Skipped: no Java files parsed."
        ));

        // 2. Non-Java chunks (file-level fallback chunks for Python/JS/TS/SQL)
        for (SourceFile file : files) {
            if (!"Java".equalsIgnoreCase(file.language()) && file.lineCount() > 0) {
                String preview = SecretRedactor.redact(file.snippet(1, Math.min(file.lineCount(), 120)));
                allChunks.add(new ExtractedChunk(
                        file.path(),
                        file.path(),
                        "FILE",
                        1,
                        Math.min(file.lineCount(), 120),
                        preview,
                        file.language(),
                        HashUtils.sha256(preview)
                ));
            }
        }

        // 3. Multi-Language Deterministic Static Analyzer
        long t1 = System.currentTimeMillis();
        List<NormalizedFinding> multiFindings = multiLanguageAnalyzer.analyze(files);
        allFindings.addAll(multiFindings);
        toolReports.add(new ToolExecutionReport(
                "codeguard-multilang-analyzer",
                "Multi",
                ToolStatus.EXECUTED,
                multiFindings.size(),
                System.currentTimeMillis() - t1,
                "1.0",
                "Deterministic static rules for Python, JavaScript, TypeScript, and SQL."
        ));

        // 4. Secret Scanner
        long t2 = System.currentTimeMillis();
        List<NormalizedFinding> secretFindings = secretScanner.scan(files);
        allFindings.addAll(secretFindings);
        toolReports.add(new ToolExecutionReport(
                "codeguard-secret-scanner",
                "Multi",
                ToolStatus.EXECUTED,
                secretFindings.size(),
                System.currentTimeMillis() - t2,
                "1.0",
                "Pattern-based secret scanner with mandatory value redaction."
        ));

        // 5. OWASP Security Analyzer
        long t3 = System.currentTimeMillis();
        List<NormalizedFinding> owaspFindings = owaspSecurityAnalyzer.analyze(files);
        allFindings.addAll(owaspFindings);
        toolReports.add(new ToolExecutionReport(
                "codeguard-owasp-analyzer",
                "Multi",
                ToolStatus.EXECUTED,
                owaspFindings.size(),
                System.currentTimeMillis() - t3,
                "1.0",
                "OWASP Top 10 static security pattern analysis with CWE mappings."
        ));

        // 5b. Backdoor & Malware Analyzer
        long tb = System.currentTimeMillis();
        List<NormalizedFinding> backdoorFindings = backdoorAnalyzer.analyze(files);
        allFindings.addAll(backdoorFindings);
        toolReports.add(new ToolExecutionReport(
                "codeguard-backdoor-analyzer",
                "Multi",
                ToolStatus.EXECUTED,
                backdoorFindings.size(),
                System.currentTimeMillis() - tb,
                "1.0",
                "Scans for reverse shells, droppers, obfuscated exec, magic bypasses, webshells, and time bombs."
        ));

        // 5c. Security Loophole Analyzer
        long tl = System.currentTimeMillis();
        List<NormalizedFinding> loopholeFindings = loopholeAnalyzer.analyze(files);
        allFindings.addAll(loopholeFindings);
        toolReports.add(new ToolExecutionReport(
                "codeguard-loophole-analyzer",
                "Multi",
                ToolStatus.EXECUTED,
                loopholeFindings.size(),
                System.currentTimeMillis() - tl,
                "1.0",
                "Checks XXE, JWT signature bypass, weak PRNG, insecure cookies, open redirects, TLS bypasses, and broad permitAll()."
        ));

        // 5d. Performance & Optimization Analyzer
        long to = System.currentTimeMillis();
        List<NormalizedFinding> optimizationFindings = optimizationAnalyzer.analyze(files);
        allFindings.addAll(optimizationFindings);
        toolReports.add(new ToolExecutionReport(
                "codeguard-optimization-analyzer",
                "Multi",
                ToolStatus.EXECUTED,
                optimizationFindings.size(),
                System.currentTimeMillis() - to,
                "1.0",
                "Detects N+1 DB loops, O(n²) nested loops, string concat in loops, regex recompilation, unbounded queries, and blocking calls."
        ));

        // 6. Optional External CLI Tools (honestly reports UNAVAILABLE if not installed)
        ExternalToolRunner.ExternalRunResult externalResult = externalToolRunner.runAvailableTools(workspaceDir, files);
        allFindings.addAll(externalResult.findings());
        toolReports.addAll(externalResult.reports());

        // 7. Architecture Analyzer (cycles + layer violations)
        long t4 = System.currentTimeMillis();
        ArchitectureResult archResult = architectureAnalyzer.analyze(javaResult.dependencies());
        List<ExtractedDependency> dependencies = archResult.dependencies();
        allFindings.addAll(archResult.findings());
        toolReports.add(new ToolExecutionReport(
                "codeguard-architecture-analyzer",
                "Java",
                ToolStatus.EXECUTED,
                archResult.findings().size(),
                System.currentTimeMillis() - t4,
                "1.0",
                "Analyzed " + dependencies.size() + " module dependency edge(s) for cycles and layer violations."
        ));

        // 8. Production Risk Analyzer (STATIC_REASONING)
        long t5 = System.currentTimeMillis();
        List<ExtractedRiskScenario> riskScenarios = productionRiskAnalyzer.analyze(files);
        toolReports.add(new ToolExecutionReport(
                "codeguard-production-risk",
                "Multi",
                ToolStatus.EXECUTED,
                riskScenarios.size(),
                System.currentTimeMillis() - t5,
                "1.0",
                "Static reasoning for timeouts, retries, shared mutable state, N+1 loops, and null guards."
        ));

        // 9. Test Gap Analyzer
        long t6 = System.currentTimeMillis();
        List<ExtractedTestGap> testGaps = testGapAnalyzer.analyze(files);
        toolReports.add(new ToolExecutionReport(
                "codeguard-test-gap-analyzer",
                "Multi",
                ToolStatus.EXECUTED,
                testGaps.size(),
                System.currentTimeMillis() - t6,
                "1.0",
                "Matched production classes/modules against test files; generated JUnit 5 skeletons for Java gaps."
        ));

        // 10. Optional AI Review (redacted + strict JSON/path/line validation)
        long t7 = System.currentTimeMillis();
        AiReviewResult aiResult = aiReviewService.review(files, "bug");
        allFindings.addAll(aiResult.findings());
        ToolStatus aiToolStatus = switch (aiResult.status()) {
            case "COMPLETED" -> ToolStatus.EXECUTED;
            case "FAILED" -> ToolStatus.FAILED;
            case "SKIPPED" -> ToolStatus.SKIPPED;
            default -> ToolStatus.UNAVAILABLE;
        };
        toolReports.add(new ToolExecutionReport(
                "ai-reviewer:" + aiResult.providerUsed(),
                "Multi",
                aiToolStatus,
                aiResult.findings().size(),
                System.currentTimeMillis() - t7,
                aiResult.providerUsed(),
                aiResult.details()
        ));

        // 11. Deduplicate findings with SHA-256 fingerprints
        List<NormalizedFinding> dedupedFindings = findingDeduplicator.deduplicate(repositoryKey, allFindings);

        return new AnalysisBundle(
                files,
                dedupedFindings,
                toolReports,
                dependencies,
                testGaps,
                riskScenarios,
                allChunks,
                languagesDetected,
                debtModules,
                aiResult.providerUsed(),
                aiResult.status()
        );
    }

    private Map<String, Integer> countLanguages(List<SourceFile> files) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (SourceFile f : files) {
            counts.merge(f.language(), 1, Integer::sum);
        }
        return counts;
    }
}
