package com.codeguard.analysis;

import com.codeguard.analysis.AnalysisModels.DebtModuleMetric;
import com.codeguard.analysis.AnalysisModels.ExtractedChunk;
import com.codeguard.analysis.AnalysisModels.ExtractedDependency;
import com.codeguard.analysis.AnalysisModels.NormalizedFinding;
import com.codeguard.analysis.AnalysisModels.SourceFile;
import com.codeguard.common.Enums.FindingCategory;
import com.codeguard.common.Enums.Severity;
import com.codeguard.common.Enums.VerificationStatus;
import com.codeguard.common.HashUtils;
import com.codeguard.common.SecretRedactor;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.StaticJavaParser;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.ImportDeclaration;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.expr.BinaryExpr;
import com.github.javaparser.ast.expr.ConditionalExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.stmt.CatchClause;
import com.github.javaparser.ast.stmt.DoStmt;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.ast.stmt.ForEachStmt;
import com.github.javaparser.ast.stmt.ForStmt;
import com.github.javaparser.ast.stmt.IfStmt;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.stmt.SwitchEntry;
import com.github.javaparser.ast.stmt.ThrowStmt;
import com.github.javaparser.ast.stmt.TryStmt;
import com.github.javaparser.ast.stmt.WhileStmt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Deterministic Java AST analyzer powered by JavaParser 3.26.4.
 */
@Component
public class JavaAstAnalyzer {

    private static final Logger log = LoggerFactory.getLogger(JavaAstAnalyzer.class);

    private static final Set<String> RESOURCE_TYPES = Set.of(
            "FileInputStream", "FileOutputStream", "BufferedReader", "BufferedWriter",
            "InputStreamReader", "OutputStreamWriter", "ZipInputStream", "ZipOutputStream",
            "Socket", "ServerSocket", "Connection", "PreparedStatement", "Statement", "ResultSet"
    );

    public record JavaAstResult(
            List<NormalizedFinding> findings,
            List<ExtractedDependency> dependencies,
            List<ExtractedChunk> chunks,
            List<DebtModuleMetric> debtMetrics,
            int parsedFilesCount,
            int parseErrorsCount
    ) {}

    public JavaAstResult analyze(List<SourceFile> files) {
        List<NormalizedFinding> findings = new ArrayList<>();
        List<ExtractedDependency> dependencies = new ArrayList<>();
        List<ExtractedChunk> chunks = new ArrayList<>();
        Map<String, int[]> moduleStats = new HashMap<>(); // [complexity, issues]

        int parsedCount = 0;
        int parseErrors = 0;

        StaticJavaParser.getParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_21);

        for (SourceFile file : files) {
            if (!"Java".equalsIgnoreCase(file.language())) {
                continue;
            }
            try {
                CompilationUnit cu = StaticJavaParser.parse(file.content());
                parsedCount++;
                analyzeCompilationUnit(file, cu, findings, dependencies, chunks, moduleStats);
            } catch (Exception e) {
                parseErrors++;
                log.debug("JavaParser could not parse {}: {}", file.path(), e.getMessage());
            }
        }

        List<DebtModuleMetric> debtMetrics = new ArrayList<>();
        for (Map.Entry<String, int[]> entry : moduleStats.entrySet()) {
            int complexity = entry.getValue()[0];
            int issues = entry.getValue()[1];
            double maintainability = Math.max(10.0, Math.min(100.0, 100.0 - (complexity * 0.65) - (issues * 3.5)));
            double estimatedHours = Math.round((issues * 0.75 + Math.max(0, complexity - 15) * 0.15) * 10.0) / 10.0;
            debtMetrics.add(new DebtModuleMetric(
                    entry.getKey(),
                    complexity,
                    0,
                    Math.round(maintainability * 10.0) / 10.0,
                    issues,
                    estimatedHours
            ));
        }

        return new JavaAstResult(findings, dependencies, chunks, debtMetrics, parsedCount, parseErrors);
    }

    private void analyzeCompilationUnit(
            SourceFile file,
            CompilationUnit cu,
            List<NormalizedFinding> findings,
            List<ExtractedDependency> dependencies,
            List<ExtractedChunk> chunks,
            Map<String, int[]> moduleStats
    ) {
        String pkgName = cu.getPackageDeclaration()
                .map(pd -> pd.getNameAsString())
                .orElse("default");
        String moduleName = pkgName;
        int[] stats = moduleStats.computeIfAbsent(moduleName, k -> new int[]{0, 0});

        // Extract imports as dependency edges
        String primaryTypeName = cu.findFirst(ClassOrInterfaceDeclaration.class)
                .map(ClassOrInterfaceDeclaration::getNameAsString)
                .orElse(simpleFileName(file.path()));
        String sourceModule = pkgName.equals("default") ? primaryTypeName : pkgName + "." + primaryTypeName;

        for (ImportDeclaration imp : cu.getImports()) {
            if (imp.isStatic() || imp.isAsterisk()) {
                continue;
            }
            String target = imp.getNameAsString();
            if (target.startsWith("java.") || target.startsWith("javax.") || target.startsWith("jakarta.")
                    || target.startsWith("org.springframework.") || target.startsWith("org.slf4j.")
                    || target.startsWith("org.junit.") || target.startsWith("org.mockito.")) {
                continue;
            }
            dependencies.add(new ExtractedDependency(sourceModule, target, "IMPORT", false, false, null));
        }

        // Class-level checks & chunking
        for (ClassOrInterfaceDeclaration type : cu.findAll(ClassOrInterfaceDeclaration.class)) {
            int startLine = lineStart(type);
            int endLine = lineEnd(type, startLine);
            String fullContent = file.snippet(startLine, Math.min(endLine, startLine + 80));
            chunks.add(new ExtractedChunk(
                    file.path(),
                    type.getNameAsString(),
                    type.isInterface() ? "INTERFACE" : "CLASS",
                    startLine,
                    endLine,
                    SecretRedactor.redact(fullContent),
                    "Java",
                    HashUtils.sha256(fullContent)
            ));

            boolean isController = hasAnnotation(type, "RestController") || hasAnnotation(type, "Controller");
            boolean isService = hasAnnotation(type, "Service");

            // Check equals / hashCode mismatch
            boolean hasEquals = false;
            boolean hasHashCode = false;
            for (MethodDeclaration m : type.getMethods()) {
                if (m.getNameAsString().equals("equals") && m.getParameters().size() == 1) {
                    hasEquals = true;
                }
                if (m.getNameAsString().equals("hashCode") && m.getParameters().isEmpty()) {
                    hasHashCode = true;
                }
            }
            if (hasEquals != hasHashCode) {
                addFinding(findings, stats,
                        "JAVA-EQUALS-HASHCODE-MISMATCH",
                        "Incomplete equals()/hashCode() Contract",
                        FindingCategory.BUG,
                        Severity.MEDIUM,
                        file,
                        startLine,
                        startLine,
                        "Class " + type.getNameAsString() + " overrides " + (hasEquals ? "equals()" : "hashCode()") + " without the other.",
                        "Class " + type.getNameAsString() + " breaks the Java Object contract by defining "
                                + (hasEquals ? "equals()" : "hashCode()") + " without " + (hasEquals ? "hashCode()" : "equals()") + ".",
                        "Hash-based collections (HashMap, HashSet) may exhibit silent lookup failures or duplicate entries.",
                        "Implement both equals() and hashCode() consistently using the same fields (or use a Java record).",
                        null,
                        VerificationStatus.CONFIRMED,
                        0.95);
            }

            // Field checks: field injection & Controller -> Repository violation
            for (FieldDeclaration field : type.getFields()) {
                int fLine = lineStart(field);
                if (hasAnnotation(field, "Autowired")) {
                    addFinding(findings, stats,
                            "JAVA-FIELD-INJECTION",
                            "Field Injection with @Autowired",
                            FindingCategory.MAINTAINABILITY,
                            Severity.LOW,
                            file,
                            fLine,
                            fLine,
                            field.toString().trim(),
                            "Field injection hides class dependencies and complicates unit testing without a Spring container.",
                            "Makes dependencies implicit, prevents immutability (final fields), and increases coupling to Spring.",
                            "Prefer constructor injection with private final fields.",
                            null,
                            VerificationStatus.CONFIRMED,
                            0.95);
                }

                String fieldType = field.getElementType().asString();
                if (isController && fieldType.endsWith("Repository")) {
                    addFinding(findings, stats,
                            "JAVA-LAYER-VIOLATION-CTRL-REPO",
                            "Layer Violation: Controller Directly Depends on Repository",
                            FindingCategory.ARCHITECTURE,
                            Severity.MEDIUM,
                            file,
                            fLine,
                            fLine,
                            type.getNameAsString() + " -> " + fieldType,
                            "Controller " + type.getNameAsString() + " directly injects " + fieldType + ", bypassing the service layer.",
                            "Mixes HTTP concerns with persistence logic, weakens transaction boundary clarity, and reduces testability.",
                            "Delegate persistence operations to a dedicated @Service class.",
                            null,
                            VerificationStatus.CONFIRMED,
                            0.92);
                }
            }

            // Method checks
            Set<String> transactionalMethods = new HashSet<>();
            for (MethodDeclaration method : type.getMethods()) {
                int mStart = lineStart(method);
                int mEnd = lineEnd(method, mStart);

                String methodSnippet = file.snippet(mStart, Math.min(mEnd, mStart + 50));
                chunks.add(new ExtractedChunk(
                        file.path(),
                        type.getNameAsString() + "." + method.getNameAsString(),
                        "METHOD",
                        mStart,
                        mEnd,
                        SecretRedactor.redact(methodSnippet),
                        "Java",
                        HashUtils.sha256(methodSnippet)
                ));

                // Cyclomatic complexity
                int complexity = calculateCyclomaticComplexity(method);
                stats[0] += complexity;
                if (complexity > 20) {
                    addFinding(findings, stats,
                            "JAVA-HIGH-COMPLEXITY",
                            "Very High Cyclomatic Complexity (" + complexity + ")",
                            FindingCategory.MAINTAINABILITY,
                            Severity.HIGH,
                            file,
                            mStart,
                            mEnd,
                            "Method " + method.getNameAsString() + " has cyclomatic complexity " + complexity,
                            "Method " + method.getNameAsString() + " has excessive branching complexity (" + complexity + "), making it hard to read and test.",
                            "Increases defect probability and slows down code review and maintenance.",
                            "Decompose the method into cohesive, well-named helper methods.",
                            null,
                            VerificationStatus.CONFIRMED,
                            0.98);
                } else if (complexity > 10) {
                    addFinding(findings, stats,
                            "JAVA-MEDIUM-COMPLEXITY",
                            "Elevated Cyclomatic Complexity (" + complexity + ")",
                            FindingCategory.MAINTAINABILITY,
                            Severity.MEDIUM,
                            file,
                            mStart,
                            mEnd,
                            "Method " + method.getNameAsString() + " has cyclomatic complexity " + complexity,
                            "Method " + method.getNameAsString() + " has cyclomatic complexity " + complexity + " (threshold: 10).",
                            "Higher branching count makes edge cases harder to reason about and verify.",
                            "Consider extracting logical branches or using guard clauses to flatten nesting.",
                            null,
                            VerificationStatus.CONFIRMED,
                            0.95);
                }

                // @Transactional issues
                if (hasAnnotation(method, "Transactional")) {
                    transactionalMethods.add(method.getNameAsString());
                    if (method.isPrivate() || method.isFinal() || method.isStatic()) {
                        addFinding(findings, stats,
                                "JAVA-TRANSACTIONAL-MODIFIER",
                                "@Transactional on Non-Overridable Method",
                                FindingCategory.BUG,
                                Severity.HIGH,
                                file,
                                mStart,
                                mStart,
                                method.getDeclarationAsString(true, true, false),
                                "Spring proxy-based @Transactional does not apply to private, final, or static methods.",
                                "Database operations in " + method.getNameAsString() + " may silently execute without a transaction.",
                                "Make the @Transactional method public/package-private non-final, or extract it to a separate Spring bean.",
                                null,
                                VerificationStatus.CONFIRMED,
                                0.96);
                    }
                }

                // Missing @Valid on @RequestBody in controllers
                if (isController) {
                    for (Parameter param : method.getParameters()) {
                        boolean hasRequestBody = param.getAnnotations().stream()
                                .anyMatch(a -> a.getNameAsString().equals("RequestBody"));
                        boolean hasValid = param.getAnnotations().stream()
                                .anyMatch(a -> a.getNameAsString().equals("Valid") || a.getNameAsString().equals("Validated"));
                        if (hasRequestBody && !hasValid && isComplexDtoType(param.getTypeAsString())) {
                            addFinding(findings, stats,
                                    "JAVA-MISSING-VALID-REQUESTBODY",
                                    "Missing @Valid on @RequestBody Parameter",
                                    FindingCategory.SECURITY,
                                    Severity.MEDIUM,
                                    file,
                                    lineStart(param),
                                    lineStart(param),
                                    param.toString(),
                                    "Controller method " + method.getNameAsString() + " accepts @RequestBody " + param.getTypeAsString() + " without @Valid/@Validated.",
                                    "Bean Validation constraints on the request DTO will not be enforced, risking malformed input reaching business logic.",
                                    "Add @Valid before @RequestBody (e.g., @Valid @RequestBody " + param.getTypeAsString() + " request).",
                                    null,
                                    VerificationStatus.PROBABLE,
                                    0.85);
                        }
                    }
                }

                // Detect self-invocation of @Transactional methods within same class
                if ((isService || !transactionalMethods.isEmpty()) && !hasAnnotation(method, "Transactional")) {
                    for (MethodCallExpr call : method.findAll(MethodCallExpr.class)) {
                        if (call.getScope().isEmpty() && transactionalMethods.contains(call.getNameAsString())) {
                            int cLine = lineStart(call);
                            addFinding(findings, stats,
                                    "JAVA-TRANSACTIONAL-SELF-INVOCATION",
                                    "Potential @Transactional Self-Invocation Bypass",
                                    FindingCategory.BUG,
                                    Severity.HIGH,
                                    file,
                                    cLine,
                                    cLine,
                                    call.toString(),
                                    "Method " + method.getNameAsString() + " calls @Transactional method " + call.getNameAsString() + "() on `this`, bypassing the Spring AOP proxy.",
                                    "Transaction boundaries declared on " + call.getNameAsString() + "() will not be started or honored.",
                                    "Move the @Transactional method to another Spring bean or annotate the outer entry method with @Transactional.",
                                    null,
                                    VerificationStatus.PROBABLE,
                                    0.85);
                        }
                    }
                }
            }
        }

        // Catch blocks: empty catch & swallowed exceptions
        for (CatchClause catchClause : cu.findAll(CatchClause.class)) {
            int cStart = lineStart(catchClause);
            int cEnd = lineEnd(catchClause, cStart);
            List<Statement> stmts = catchClause.getBody().getStatements();
            if (stmts.isEmpty()) {
                addFinding(findings, stats,
                        "JAVA-EMPTY-CATCH",
                        "Empty Catch Block Swallows Exception",
                        FindingCategory.RELIABILITY,
                        Severity.HIGH,
                        file,
                        cStart,
                        cEnd,
                        "catch (" + catchClause.getParameter() + ") { }",
                        "An empty catch block silently suppresses errors without logging or rethrowing.",
                        "Failures become invisible in production, making outages and data corruption difficult to diagnose.",
                        "Log the exception with context, handle recovery explicitly, or rethrow a domain exception.",
                        null,
                        VerificationStatus.CONFIRMED,
                        0.98);
            } else if (stmts.size() == 1 && isOnlyPrintStackTrace(stmts.get(0))) {
                addFinding(findings, stats,
                        "JAVA-PRINT-STACKTRACE",
                        "Exception Handled Only with printStackTrace()",
                        FindingCategory.OBSERVABILITY,
                        Severity.MEDIUM,
                        file,
                        cStart,
                        cEnd,
                        stmts.get(0).toString().trim(),
                        "Calling printStackTrace() writes unstructured output to stderr and discards the exception without structured logging or propagation.",
                        "Errors can be lost in production log aggregation and execution continues in an uncertain state.",
                        "Use SLF4J logger (log.error(\"Context\", e)) and decide whether to recover or rethrow.",
                        null,
                        VerificationStatus.CONFIRMED,
                        0.95);
            } else if (isSwallowingWithoutRethrow(stmts) && isGenericException(catchClause)) {
                boolean hasThrow = !catchClause.getBody().findAll(ThrowStmt.class).isEmpty();
                if (!hasThrow) {
                    addFinding(findings, stats,
                            "JAVA-SWALLOWED-GENERIC-EXCEPTION",
                            "Broad Exception Caught Without Rethrow",
                            FindingCategory.RELIABILITY,
                            Severity.LOW,
                            file,
                            cStart,
                            cEnd,
                            "catch (" + catchClause.getParameter() + ")",
                            "A broad Exception/Throwable is caught and not rethrown.",
                            "May mask unexpected runtime errors and leave transactions or state inconsistent.",
                            "Catch specific exception types and ensure proper error propagation or explicit fallback behavior.",
                            null,
                            VerificationStatus.REQUIRES_VERIFICATION,
                            0.72);
                }
            }
        }

        // System.out.println / System.err.println
        for (MethodCallExpr call : cu.findAll(MethodCallExpr.class)) {
            int line = lineStart(call);
            String scopeStr = call.getScope().map(Object::toString).orElse("");
            String name = call.getNameAsString();

            if ((scopeStr.equals("System.out") || scopeStr.equals("System.err"))
                    && (name.equals("println") || name.equals("print") || name.equals("printf"))) {
                addFinding(findings, stats,
                        "JAVA-SYSTEM-OUT",
                        "Direct Use of " + scopeStr + "." + name + "()",
                        FindingCategory.OBSERVABILITY,
                        Severity.LOW,
                        file,
                        line,
                        line,
                        call.toString(),
                        "Direct console output bypasses structured logging frameworks and log level filtering.",
                        "Reduces observability and prevents correlation IDs or log routing in production.",
                        "Replace with an SLF4J logger (e.g., log.info(...) / log.error(...)).",
                        null,
                        VerificationStatus.CONFIRMED,
                        0.95);
            }

            // Unguarded Optional.get()
            if (name.equals("get") && call.getArguments().isEmpty()) {
                String callText = call.toString();
                if (callText.toLowerCase().contains("findby") || callText.toLowerCase().contains("optional")) {
                    addFinding(findings, stats,
                            "JAVA-UNGUARDED-OPTIONAL-GET",
                            "Potential NoSuchElementException on Unguarded .get()",
                            FindingCategory.BUG,
                            Severity.MEDIUM,
                            file,
                            line,
                            line,
                            callText,
                            "Calling .get() directly on an Optional/repository lookup without isPresent() can throw NoSuchElementException.",
                            "Can cause unhandled 500 errors or crash worker threads when records are missing.",
                            "Use .orElseThrow(() -> ...) or .map(...).orElse(...) instead of raw .get().",
                            null,
                            VerificationStatus.PROBABLE,
                            0.78);
                }
            }
        }

        // Resource leak pattern: resource instantiation outside try-with-resources
        for (ObjectCreationExpr oce : cu.findAll(ObjectCreationExpr.class)) {
            String typeName = oce.getType().getNameAsString();
            if (RESOURCE_TYPES.contains(typeName) && !isInsideTryWithResources(oce)) {
                int line = lineStart(oce);
                addFinding(findings, stats,
                        "JAVA-RESOURCE-LEAK",
                        "Potential Resource Leak: " + typeName + " Outside try-with-resources",
                        FindingCategory.RELIABILITY,
                        Severity.MEDIUM,
                        file,
                        line,
                        line,
                        oce.toString(),
                        typeName + " implements Closeable/AutoCloseable but is instantiated outside a try-with-resources header.",
                        "May leak file descriptors, sockets, or database connections under exceptions or high load.",
                        "Wrap " + typeName + " allocation inside a try-with-resources statement.",
                        null,
                        VerificationStatus.PROBABLE,
                        0.76);
            }
        }
    }

    private int calculateCyclomaticComplexity(MethodDeclaration method) {
        int complexity = 1;
        complexity += method.findAll(IfStmt.class).size();
        complexity += method.findAll(ForStmt.class).size();
        complexity += method.findAll(ForEachStmt.class).size();
        complexity += method.findAll(WhileStmt.class).size();
        complexity += method.findAll(DoStmt.class).size();
        complexity += method.findAll(CatchClause.class).size();
        complexity += method.findAll(ConditionalExpr.class).size();
        for (SwitchEntry entry : method.findAll(SwitchEntry.class)) {
            if (!entry.getLabels().isEmpty()) {
                complexity++;
            }
        }
        for (BinaryExpr bin : method.findAll(BinaryExpr.class)) {
            if (bin.getOperator() == BinaryExpr.Operator.AND || bin.getOperator() == BinaryExpr.Operator.OR) {
                complexity++;
            }
        }
        return complexity;
    }

    private boolean isOnlyPrintStackTrace(Statement stmt) {
        if (stmt instanceof ExpressionStmt es && es.getExpression() instanceof MethodCallExpr mc) {
            return mc.getNameAsString().equals("printStackTrace");
        }
        return false;
    }

    private boolean isSwallowingWithoutRethrow(List<Statement> stmts) {
        return !stmts.isEmpty() && stmts.size() <= 2;
    }

    private boolean isGenericException(CatchClause cc) {
        String type = cc.getParameter().getTypeAsString();
        return type.equals("Exception") || type.equals("Throwable") || type.equals("RuntimeException");
    }

    private boolean isInsideTryWithResources(Node node) {
        Node current = node.getParentNode().orElse(null);
        while (current != null) {
            if (current instanceof TryStmt ts && !ts.getResources().isEmpty()) {
                for (Node res : ts.getResources()) {
                    if (isAncestor(res, node)) {
                        return true;
                    }
                }
            }
            if (current instanceof MethodDeclaration) {
                break;
            }
            current = current.getParentNode().orElse(null);
        }
        return false;
    }

    private boolean isAncestor(Node potentialAncestor, Node target) {
        Node cur = target;
        while (cur != null) {
            if (cur == potentialAncestor) return true;
            cur = cur.getParentNode().orElse(null);
        }
        return false;
    }

    private boolean hasAnnotation(com.github.javaparser.ast.nodeTypes.NodeWithAnnotations<?> node, String name) {
        return node.getAnnotations().stream()
                .anyMatch(a -> a.getNameAsString().equals(name) || a.getNameAsString().endsWith("." + name));
    }

    private boolean isComplexDtoType(String type) {
        return !Set.of("String", "Integer", "Long", "Boolean", "Double", "byte[]", "Object").contains(type);
    }

    private int lineStart(Node node) {
        return node.getBegin().map(p -> p.line).orElse(1);
    }

    private int lineEnd(Node node, int fallback) {
        return node.getEnd().map(p -> p.line).orElse(fallback);
    }

    private String simpleFileName(String path) {
        String n = path.replace('\\', '/');
        int slash = n.lastIndexOf('/');
        String file = slash >= 0 ? n.substring(slash + 1) : n;
        return file.endsWith(".java") ? file.substring(0, file.length() - 5) : file;
    }

    private void addFinding(
            List<NormalizedFinding> sink,
            int[] stats,
            String ruleId,
            String title,
            FindingCategory category,
            Severity severity,
            SourceFile file,
            int startLine,
            int endLine,
            String evidence,
            String description,
            String impact,
            String remediation,
            String suggestedFix,
            VerificationStatus verificationStatus,
            double confidence
    ) {
        stats[1]++;
        String snippet = SecretRedactor.redact(file.snippet(startLine, Math.min(endLine, startLine + 8)));
        sink.add(new NormalizedFinding(
                ruleId,
                null,
                title,
                category,
                severity,
                file.path(),
                Math.max(1, startLine),
                Math.max(Math.max(1, startLine), endLine),
                SecretRedactor.redact(evidence),
                snippet,
                description,
                impact,
                remediation,
                suggestedFix,
                "javaparser-ast",
                verificationStatus,
                confidence,
                null,
                null,
                false
        ));
    }
}
