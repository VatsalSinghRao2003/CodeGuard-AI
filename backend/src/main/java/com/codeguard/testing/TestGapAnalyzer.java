package com.codeguard.testing;

import com.codeguard.analysis.AnalysisModels.ExtractedTestGap;
import com.codeguard.analysis.AnalysisModels.SourceFile;
import com.codeguard.common.Enums.Severity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Matches public service/controller classes against existing unit/integration test files
 * and emits reviewable JUnit 5 candidate test skeletons for Java gaps.
 */
@Component
public class TestGapAnalyzer {

    private static final Pattern JAVA_PUBLIC_CLASS = Pattern.compile(
            "\\bpublic\\s+(?:final\\s+)?class\\s+([A-Z][A-Za-z0-9_]*)"
    );
    private static final Pattern TS_EXPORT_CLASS_OR_FN = Pattern.compile(
            "export\\s+(?:default\\s+)?(?:class|function)\\s+([A-Za-z0-9_]+)"
    );

    public List<ExtractedTestGap> analyze(List<SourceFile> files) {
        Set<String> testFileNamesLower = new HashSet<>();
        for (SourceFile f : files) {
            String lower = f.path().replace('\\', '/').toLowerCase(Locale.ROOT);
            if (isTestFile(lower)) {
                int slash = lower.lastIndexOf('/');
                testFileNamesLower.add(slash >= 0 ? lower.substring(slash + 1) : lower);
            }
        }

        List<ExtractedTestGap> gaps = new ArrayList<>();
        for (SourceFile file : files) {
            String normalizedPath = file.path().replace('\\', '/');
            String lowerPath = normalizedPath.toLowerCase(Locale.ROOT);
            if (isTestFile(lowerPath)) {
                continue;
            }

            if ("Java".equalsIgnoreCase(file.language())) {
                analyzeJavaFile(file, testFileNamesLower, gaps);
            } else if ("TypeScript".equalsIgnoreCase(file.language()) || "JavaScript".equalsIgnoreCase(file.language())) {
                analyzeJsTsFile(file, testFileNamesLower, gaps);
            } else if ("Python".equalsIgnoreCase(file.language())) {
                analyzePythonFile(file, testFileNamesLower, gaps);
            }
        }
        return gaps;
    }

    private void analyzeJavaFile(SourceFile file, Set<String> testFiles, List<ExtractedTestGap> gaps) {
        Matcher m = JAVA_PUBLIC_CLASS.matcher(file.content());
        if (!m.find()) {
            return;
        }
        String className = m.group(1);
        boolean isHighPriority = className.endsWith("Service")
                || className.endsWith("Controller")
                || className.endsWith("Analyzer")
                || className.endsWith("Security")
                || className.endsWith("Manager");
        if (!isHighPriority) {
            return;
        }

        String lowerClass = className.toLowerCase(Locale.ROOT);
        boolean hasTest = testFiles.stream()
                .anyMatch(t -> t.startsWith(lowerClass + "test.") || t.startsWith(lowerClass + "tests.") || t.startsWith(lowerClass + "it."));

        if (!hasTest) {
            Severity risk = className.endsWith("Controller") || className.endsWith("Security")
                    ? Severity.HIGH : Severity.MEDIUM;
            gaps.add(new ExtractedTestGap(
                    file.path(),
                    className,
                    "MISSING_UNIT_TEST",
                    risk,
                    "No matching JUnit test file (*Test.java / *Tests.java) found for public " + className + ".",
                    buildJUnit5Skeleton(className)
            ));
        }
    }

    private void analyzeJsTsFile(SourceFile file, Set<String> testFiles, List<ExtractedTestGap> gaps) {
        String lower = file.path().toLowerCase(Locale.ROOT);
        if (!lower.contains("service") && !lower.contains("controller") && !lower.contains("auth")) {
            return;
        }
        String baseName = stripExtension(fileName(lower));
        boolean hasTest = testFiles.stream().anyMatch(t ->
                t.startsWith(baseName + ".test.") || t.startsWith(baseName + ".spec."));
        if (!hasTest) {
            Matcher m = TS_EXPORT_CLASS_OR_FN.matcher(file.content());
            String symbol = m.find() ? m.group(1) : baseName;
            gaps.add(new ExtractedTestGap(
                    file.path(),
                    symbol,
                    "MISSING_UNIT_TEST",
                    Severity.MEDIUM,
                    "No matching *.test.* or *.spec.* file found for " + symbol + ".",
                    null
            ));
        }
    }

    private void analyzePythonFile(SourceFile file, Set<String> testFiles, List<ExtractedTestGap> gaps) {
        String lower = file.path().toLowerCase(Locale.ROOT);
        String baseName = stripExtension(fileName(lower));
        if (baseName.equals("__init__") || (!lower.contains("service") && !lower.contains("api") && !lower.contains("auth"))) {
            return;
        }
        boolean hasTest = testFiles.stream().anyMatch(t ->
                t.equals("test_" + baseName + ".py") || t.equals(baseName + "_test.py"));
        if (!hasTest) {
            gaps.add(new ExtractedTestGap(
                    file.path(),
                    baseName,
                    "MISSING_UNIT_TEST",
                    Severity.MEDIUM,
                    "No matching pytest file (test_" + baseName + ".py) found.",
                    null
            ));
        }
    }

    private String buildJUnit5Skeleton(String className) {
        String varName = Character.toLowerCase(className.charAt(0)) + className.substring(1);
        return """
                import org.junit.jupiter.api.Test;
                import org.junit.jupiter.api.extension.ExtendWith;
                import org.mockito.InjectMocks;
                import org.mockito.junit.jupiter.MockitoExtension;

                import static org.junit.jupiter.api.Assertions.*;

                @ExtendWith(MockitoExtension.class)
                class %sTest {

                    @InjectMocks
                    private %s %s;

                    @Test
                    void shouldHandleValidInput() {
                        // Arrange
                        // TODO: configure mock dependencies and input fixtures

                        // Act
                        // var result = %s.execute(...);

                        // Assert
                        assertNotNull(%s);
                    }

                    @Test
                    void shouldHandleEdgeCaseOrInvalidInput() {
                        // TODO: assert expected exception or fallback behavior
                    }
                }
                """.formatted(className, className, varName, varName, varName);
    }

    private boolean isTestFile(String lowerPath) {
        return lowerPath.contains("/test/")
                || lowerPath.contains("/tests/")
                || lowerPath.contains("__tests__")
                || lowerPath.endsWith("test.java")
                || lowerPath.endsWith("tests.java")
                || lowerPath.endsWith("it.java")
                || lowerPath.endsWith(".test.ts")
                || lowerPath.endsWith(".spec.ts")
                || lowerPath.endsWith(".test.js")
                || lowerPath.endsWith(".spec.js")
                || fileName(lowerPath).startsWith("test_")
                || lowerPath.endsWith("_test.py");
    }

    private String fileName(String path) {
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    private String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(0, dot) : name;
    }
}
