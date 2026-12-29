package com.codeguard.architecture;

import com.codeguard.analysis.AnalysisModels.ExtractedDependency;
import com.codeguard.analysis.AnalysisModels.NormalizedFinding;
import com.codeguard.common.Enums.FindingCategory;
import com.codeguard.common.Enums.Severity;
import com.codeguard.common.Enums.VerificationStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Analyzes module dependency graphs for circular dependencies (DFS) and architectural layer violations.
 */
@Component
public class ArchitectureAnalyzer {

    public record ArchitectureResult(
            List<ExtractedDependency> dependencies,
            List<NormalizedFinding> findings
    ) {}

    public ArchitectureResult analyze(List<ExtractedDependency> rawDependencies) {
        if (rawDependencies == null || rawDependencies.isEmpty()) {
            return new ArchitectureResult(List.of(), List.of());
        }

        // Build adjacency list
        Map<String, Set<String>> graph = new HashMap<>();
        for (ExtractedDependency dep : rawDependencies) {
            graph.computeIfAbsent(dep.sourceModule(), k -> new HashSet<>()).add(dep.targetModule());
        }

        // DFS cycle detection to find edges participating in cycles
        Set<String> cyclicEdges = new HashSet<>();
        Set<String> visited = new HashSet<>();
        Set<String> onStack = new HashSet<>();
        Deque<String> stack = new ArrayDeque<>();

        for (String node : graph.keySet()) {
            if (!visited.contains(node)) {
                dfs(node, graph, visited, onStack, stack, cyclicEdges);
            }
        }

        List<ExtractedDependency> enriched = new ArrayList<>();
        List<NormalizedFinding> findings = new ArrayList<>();
        Set<String> reportedCycles = new HashSet<>();

        for (ExtractedDependency dep : rawDependencies) {
            String edgeKey = dep.sourceModule() + "->" + dep.targetModule();
            boolean isCircular = dep.isCircular() || cyclicEdges.contains(edgeKey);
            String violationNote = dep.violationNote();
            boolean isViolation = dep.isViolation();

            String layerViolation = detectLayerViolation(dep.sourceModule(), dep.targetModule());
            if (layerViolation != null) {
                isViolation = true;
                violationNote = layerViolation;
                findings.add(new NormalizedFinding(
                        "ARCH-LAYER-VIOLATION",
                        null,
                        "Architectural Layer Violation: " + simpleName(dep.sourceModule()) + " -> " + simpleName(dep.targetModule()),
                        FindingCategory.ARCHITECTURE,
                        Severity.MEDIUM,
                        dep.sourceModule(),
                        1,
                        1,
                        edgeKey,
                        edgeKey,
                        layerViolation,
                        "Tight coupling across architectural layers weakens separation of concerns and maintainability.",
                        "Route calls through the appropriate intermediate layer (e.g., Controller -> Service -> Repository).",
                        null,
                        "codeguard-architecture-analyzer",
                        VerificationStatus.CONFIRMED,
                        0.90,
                        null,
                        null,
                        false
                ));
            }

            if (isCircular && reportedCycles.add(edgeKey)) {
                findings.add(new NormalizedFinding(
                        "ARCH-CIRCULAR-DEPENDENCY",
                        null,
                        "Circular Dependency Involving " + simpleName(dep.sourceModule()),
                        FindingCategory.ARCHITECTURE,
                        Severity.HIGH,
                        dep.sourceModule(),
                        1,
                        1,
                        edgeKey,
                        edgeKey,
                        "Module " + dep.sourceModule() + " participates in a circular dependency with " + dep.targetModule() + ".",
                        "Cycles make builds, testing, refactoring, and Spring bean initialization fragile.",
                        "Extract shared interfaces/models into a common lower-level module or invert the dependency.",
                        null,
                        "codeguard-architecture-analyzer",
                        VerificationStatus.CONFIRMED,
                        0.95,
                        null,
                        null,
                        false
                ));
            }

            enriched.add(new ExtractedDependency(
                    dep.sourceModule(),
                    dep.targetModule(),
                    dep.dependencyType(),
                    isCircular,
                    isViolation,
                    violationNote
            ));
        }

        return new ArchitectureResult(enriched, findings);
    }

    private void dfs(
            String node,
            Map<String, Set<String>> graph,
            Set<String> visited,
            Set<String> onStack,
            Deque<String> stack,
            Set<String> cyclicEdges
    ) {
        visited.add(node);
        onStack.add(node);
        stack.push(node);

        for (String neighbor : graph.getOrDefault(node, Set.of())) {
            if (!visited.contains(neighbor)) {
                if (graph.containsKey(neighbor)) {
                    dfs(neighbor, graph, visited, onStack, stack, cyclicEdges);
                }
            } else if (onStack.contains(neighbor)) {
                // Record the back-edge and cycle edges currently on the stack
                cyclicEdges.add(node + "->" + neighbor);
                String prev = node;
                for (String s : stack) {
                    if (s.equals(neighbor)) {
                        break;
                    }
                    if (!s.equals(node)) {
                        cyclicEdges.add(s + "->" + prev);
                        prev = s;
                    }
                }
            }
        }

        stack.pop();
        onStack.remove(node);
    }

    private String detectLayerViolation(String source, String target) {
        String s = source.toLowerCase(Locale.ROOT);
        String t = target.toLowerCase(Locale.ROOT);

        if (s.contains("controller") && t.contains("repository")) {
            return "Controller layer should not directly depend on Repository layer.";
        }
        if ((s.contains("entity") || s.contains("domain")) && (t.contains("controller") || t.contains("service"))) {
            return "Domain/Entity model should not depend on Controller or Service layer.";
        }
        if (s.contains("repository") && t.contains("controller")) {
            return "Repository layer should not depend on Controller layer.";
        }
        return null;
    }

    private String simpleName(String fqn) {
        if (fqn == null) return "";
        int dot = fqn.lastIndexOf('.');
        return dot >= 0 ? fqn.substring(dot + 1) : fqn;
    }
}
