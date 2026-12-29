package com.codeguard.analysis;

import com.codeguard.analysis.AnalysisModels.NormalizedFinding;
import com.codeguard.analysis.AnalysisModels.SourceFile;
import com.codeguard.common.Enums.FindingCategory;
import com.codeguard.common.Enums.Severity;
import com.codeguard.common.Enums.VerificationStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Industry-level performance and optimization analyzer.
 * Detects concrete optimization hotspots (N+1 queries, string concatenation in loops,
 * regex compilation inside loops, unbounded SELECT * / findAll(), nested loop O(n^2) risks,
 * blocking Thread.sleep calls) and provides concrete refactoring suggestions.
 */
@Component
public class OptimizationAnalyzer {

    private static final String TOOL = "codeguard-optimization-analyzer";

    private static final Pattern LOOP_START = Pattern.compile("\\b(for|while)\\s*\\(");
    private static final Pattern STRING_CONCAT_LOOP = Pattern.compile("\\b[a-zA-Z_]\\w*\\s*\\+=\\s*[\"']|\\b[a-zA-Z_]\\w*\\s*=\\s*[a-zA-Z_]\\w*\\s*\\+\\s*[\"']");
    private static final Pattern REGEX_COMPILE = Pattern.compile("Pattern\\.compile\\s*\\(|new\\s+RegExp\\s*\\(|re\\.compile\\s*\\(");
    private static final Pattern DB_CALL_IN_LOOP = Pattern.compile("\\.(findBy\\w*|findOne\\w*|findAll\\w*|save\\w*|getOne|selectOne\\w*|executeQuery|query)\\s*\\(");
    private static final Pattern UNBOUNDED_QUERY = Pattern.compile("(?i)(SELECT\\s+\\*\\s+FROM\\s+\\w+(?!.*\\bLIMIT\\b)|\\.findAll\\(\\s*\\))");
    private static final Pattern BLOCKING_SLEEP = Pattern.compile("\\b(Thread\\.sleep|time\\.sleep)\\s*\\(");
    private static final Pattern UNBUFFERED_IO = Pattern.compile("new\\s+FileInputStream\\s*\\(|new\\s+FileOutputStream\\s*\\(");

    public List<NormalizedFinding> analyze(List<SourceFile> files) {
        List<NormalizedFinding> findings = new ArrayList<>();

        for (SourceFile file : files) {
            String lang = file.language();
            if ("Markdown".equals(lang) || "JSON".equals(lang) || "YAML".equals(lang) || "Properties".equals(lang)) {
                continue;
            }
            String[] lines = file.lines();
            int loopDepth = 0;
            int braceDepth = 0;
            List<Integer> loopBraceStack = new ArrayList<>();

            for (int i = 0; i < lines.length; i++) {
                String line = lines[i];
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("//") || trimmed.startsWith("#") || trimmed.startsWith("*")) {
                    continue;
                }

                boolean isLoopLine = LOOP_START.matcher(trimmed).find();
                if (isLoopLine && loopDepth >= 1) {
                    findings.add(finding(
                            "OPT-NESTED-LOOP",
                            "Nested Loop Detected — Potential O(n²) Time Complexity",
                            Severity.MEDIUM,
                            file.path(), i + 1, trimmed,
                            "A loop is nested inside another loop, which can degrade quadratically as input grows.",
                            "CPU spikes and high latency on larger datasets (10x input → 100x work).",
                            "Index the inner lookup into a HashMap/Set for O(1) lookup, reducing overall complexity from O(n²) to O(n) (~70-95% speedup on large collections).",
                            "Map<Key, Value> index = items.stream().collect(Collectors.toMap(Item::getId, Function.identity()));"
                    ));
                }

                if (loopDepth >= 1) {
                    if (STRING_CONCAT_LOOP.matcher(trimmed).find() && "Java".equals(lang)) {
                        findings.add(finding(
                                "OPT-STRING-CONCAT-LOOP",
                                "String Concatenation Inside Loop (O(n²) Allocations)",
                                Severity.MEDIUM,
                                file.path(), i + 1, trimmed,
                                "Repeated immutable String concatenation inside a loop allocates a new char array every iteration.",
                                "Excessive GC pressure and memory allocation churn under load.",
                                "Use `StringBuilder` pre-sized if possible to cut allocations from O(n²) to O(n) (~60-90% less memory churn).",
                                "StringBuilder sb = new StringBuilder(); /* inside loop: */ sb.append(part);"
                        ));
                    }
                    if (REGEX_COMPILE.matcher(trimmed).find()) {
                        findings.add(finding(
                                "OPT-REGEX-IN-LOOP",
                                "Regex Compiled Repeatedly Inside Loop",
                                Severity.LOW,
                                file.path(), i + 1, trimmed,
                                "Compiling a regular expression inside a loop wastes CPU on every iteration.",
                                "Unnecessary CPU overhead in hot paths.",
                                "Hoist `Pattern.compile(...)` to a `private static final Pattern` constant (~5-20x faster per match).",
                                "private static final Pattern PATTERN = Pattern.compile(\"...\");"
                        ));
                    }
                    if (DB_CALL_IN_LOOP.matcher(trimmed).find() && !file.path().toLowerCase().contains("test")) {
                        findings.add(finding(
                                "OPT-N-PLUS-ONE-LOOP",
                                "Potential N+1 Database Query Inside Loop",
                                Severity.HIGH,
                                file.path(), i + 1, trimmed,
                                "A repository/database query appears to execute once per loop iteration.",
                                "Latency scales linearly with N round-trips and can exhaust DB connection pools.",
                                "Batch-load records once using `findAllById(...)` or a JOIN FETCH query before the loop (~80-95% fewer DB round-trips).",
                                "Map<UUID, Entity> byId = repo.findAllById(ids).stream().collect(Collectors.toMap(Entity::getId, e -> e));"
                        ));
                    }
                }

                if (UNBOUNDED_QUERY.matcher(trimmed).find() && !file.path().toLowerCase().contains("test")) {
                    findings.add(finding(
                            "OPT-UNBOUNDED-QUERY",
                            "Unbounded Query (SELECT * or findAll() Without Pagination)",
                            Severity.MEDIUM,
                            file.path(), i + 1, trimmed,
                            "Fetching all columns/rows without pagination or projection risks high memory usage.",
                            "Can cause OutOfMemoryError and high network egress as tables grow.",
                            "Select explicit columns and paginate results with `Pageable` / `LIMIT` (~40-80% less memory & payload).",
                            "repo.findAll(PageRequest.of(page, Math.min(size, 100)))"
                    ));
                }

                if (BLOCKING_SLEEP.matcher(trimmed).find() && !file.path().toLowerCase().contains("test")) {
                    findings.add(finding(
                            "OPT-BLOCKING-SLEEP",
                            "Blocking Sleep Call in Application Code",
                            Severity.MEDIUM,
                            file.path(), i + 1, trimmed,
                            "Blocking thread sleep ties up worker threads and degrades throughput.",
                            "Reduced concurrency and potential thread pool starvation under load.",
                            "Use scheduled executors, async retry/backoff, or non-blocking timers instead of sleeping on request threads.",
                            "// Use ScheduledExecutorService or non-blocking backoff instead of Thread.sleep(...)"
                    ));
                }

                if (UNBUFFERED_IO.matcher(trimmed).find() && "Java".equals(lang)) {
                    findings.add(finding(
                            "OPT-UNBUFFERED-IO",
                            "Unbuffered File Stream (Wrap with BufferedInputStream/OutputStream)",
                            Severity.LOW,
                            file.path(), i + 1, trimmed,
                            "Unbuffered byte-by-byte stream I/O causes excessive OS syscalls.",
                            "Significantly slower disk/file processing on large files.",
                            "Wrap file streams with `BufferedInputStream`/`BufferedOutputStream` or use `Files.newBufferedReader`.",
                            "try (var in = new BufferedInputStream(new FileInputStream(file))) { ... }"
                    ));
                }

                int openBraces = countChar(trimmed, '{');
                int closeBraces = countChar(trimmed, '}');
                if (isLoopLine && openBraces > 0) {
                    loopBraceStack.add(braceDepth + 1);
                    loopDepth++;
                }
                braceDepth += (openBraces - closeBraces);
                while (!loopBraceStack.isEmpty() && braceDepth < loopBraceStack.get(loopBraceStack.size() - 1)) {
                    loopBraceStack.remove(loopBraceStack.size() - 1);
                    loopDepth = Math.max(0, loopDepth - 1);
                }
            }
        }
        return findings;
    }

    private NormalizedFinding finding(String ruleId, String title, Severity severity,
                                      String filePath, int line, String snippet,
                                      String description, String impact,
                                      String remediation, String suggestedFix) {
        return new NormalizedFinding(
                ruleId,
                "",
                title,
                FindingCategory.PERFORMANCE,
                severity,
                filePath,
                line,
                line,
                snippet,
                snippet,
                description,
                impact,
                remediation,
                suggestedFix,
                TOOL,
                VerificationStatus.PROBABLE,
                0.80,
                null,
                null,
                false
        );
    }

    private int countChar(String s, char target) {
        int count = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == target) count++;
        }
        return count;
    }
}
