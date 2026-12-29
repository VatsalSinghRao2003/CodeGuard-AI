package com.codeguard.productionrisk;

import com.codeguard.analysis.AnalysisModels.ExtractedRiskScenario;
import com.codeguard.analysis.AnalysisModels.SourceFile;
import com.codeguard.common.Enums.Severity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Predicts potential production failure scenarios using static reasoning.
 * All emitted scenarios are honestly tagged STATIC_REASONING.
 */
@Component
public class ProductionRiskAnalyzer {

    private static final String STATUS_STATIC = "STATIC_REASONING";

    private static final Pattern HTTP_CLIENT_NO_TIMEOUT = Pattern.compile(
            "(new\\s+RestTemplate\\s*\\(\\)|HttpClient\\.newHttpClient\\s*\\(\\)|requests\\.(get|post|put|delete)\\s*\\((?![^)]*timeout)|axios\\.(get|post|put|delete)\\s*\\((?![^)]*timeout))"
    );
    private static final Pattern RETRY_PATTERN = Pattern.compile(
            "(@Retryable|maxRetries|retryCount|for\\s*\\([^)]*retry|while\\s*\\([^)]*retry)"
    );
    private static final Pattern MUTABLE_STATIC_SHARED = Pattern.compile(
            "static\\s+(?!final\\b).*(HashMap|ArrayList|HashSet|SimpleDateFormat|DateFormat|Calendar|Map<|List<|Set<)"
    );
    private static final Pattern DB_IN_LOOP_HINT = Pattern.compile(
            "\\.(save|findBy|deleteBy|executeQuery|executeUpdate)\\s*\\("
    );
    private static final Pattern LOOP_HEADER = Pattern.compile(
            "\\b(for|while)\\s*\\(|\\.forEach\\s*\\("
    );
    private static final Pattern UNGUARDED_OPTIONAL = Pattern.compile(
            "\\b(findBy\\w+\\([^)]*\\)\\.get\\s*\\(|\\.orElse\\(null\\))"
    );

    public List<ExtractedRiskScenario> analyze(List<SourceFile> files) {
        List<ExtractedRiskScenario> scenarios = new ArrayList<>();
        for (SourceFile file : files) {
            if (!isCodeFile(file.language())) {
                continue;
            }
            String[] lines = file.lines();
            boolean inLoopWindow = false;
            int loopCountdown = 0;

            for (int i = 0; i < lines.length; i++) {
                String line = lines[i];
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("//") || trimmed.startsWith("*")) {
                    continue;
                }
                int lineNo = i + 1;

                if (HTTP_CLIENT_NO_TIMEOUT.matcher(line).find()) {
                    scenarios.add(new ExtractedRiskScenario(
                            "External HTTP Call Without Explicit Timeout",
                            file.path() + ":" + lineNo,
                            Severity.HIGH,
                            trimmed,
                            "Hung or slow upstream dependencies can exhaust request threads and cause cascading service outages.",
                            "Configure explicit connect and read/request timeouts and apply circuit breakers or bulkheads.",
                            STATUS_STATIC
                    ));
                }

                if (RETRY_PATTERN.matcher(line).find()) {
                    scenarios.add(new ExtractedRiskScenario(
                            "Potential Retry Amplification",
                            file.path() + ":" + lineNo,
                            Severity.MEDIUM,
                            trimmed,
                            "Unbounded or un-jittered retries during partial outages can multiply traffic and delay recovery.",
                            "Apply exponential backoff with jitter, strict retry budgets, and ensure idempotency.",
                            STATUS_STATIC
                    ));
                }

                if (MUTABLE_STATIC_SHARED.matcher(line).find()) {
                    scenarios.add(new ExtractedRiskScenario(
                            "Mutable Static Shared State (Concurrency Risk)",
                            file.path() + ":" + lineNo,
                            Severity.HIGH,
                            trimmed,
                            "Non-thread-safe mutable static fields (e.g., HashMap, SimpleDateFormat) can cause race conditions or corrupted data under concurrent load.",
                            "Use immutable constants, thread-safe types (ConcurrentHashMap, DateTimeFormatter), or instance-scoped state.",
                            STATUS_STATIC
                    ));
                }

                if (UNGUARDED_OPTIONAL.matcher(line).find()) {
                    scenarios.add(new ExtractedRiskScenario(
                            "Missing Null / Absence Guard on Persistence Lookup",
                            file.path() + ":" + lineNo,
                            Severity.MEDIUM,
                            trimmed,
                            "Missing database records can trigger unexpected NullPointerException or NoSuchElementException in production.",
                            "Use orElseThrow() with a domain 404 exception or handle absence explicitly.",
                            STATUS_STATIC
                    ));
                }

                if (LOOP_HEADER.matcher(line).find()) {
                    inLoopWindow = true;
                    loopCountdown = 6;
                } else if (inLoopWindow) {
                    if (DB_IN_LOOP_HINT.matcher(line).find()) {
                        scenarios.add(new ExtractedRiskScenario(
                                "N+1 / Database Call Inside Loop",
                                file.path() + ":" + lineNo,
                                Severity.HIGH,
                                trimmed,
                                "Per-iteration database queries scale linearly with input size and can saturate connection pools.",
                                "Batch reads/writes using IN clauses, JOIN FETCH, or saveAll().",
                                STATUS_STATIC
                        ));
                        inLoopWindow = false;
                        loopCountdown = 0;
                    } else if (--loopCountdown <= 0) {
                        inLoopWindow = false;
                    }
                }
            }
        }
        return scenarios;
    }

    private boolean isCodeFile(String language) {
        return "Java".equalsIgnoreCase(language)
                || "Kotlin".equalsIgnoreCase(language)
                || "Python".equalsIgnoreCase(language)
                || "JavaScript".equalsIgnoreCase(language)
                || "TypeScript".equalsIgnoreCase(language);
    }
}
