package com.codeguard.analytics;

import com.codeguard.architecture.DependencyRecord;
import com.codeguard.architecture.DependencyRecordRepository;
import com.codeguard.audit.AuditLogRepository;
import com.codeguard.auth.AuthenticatedUser;
import com.codeguard.common.Enums.FindingCategory;
import com.codeguard.common.Enums.ReviewStatus;
import com.codeguard.common.Enums.Severity;
import com.codeguard.organization.OrganizationService;
import com.codeguard.repository.RepoEntity;
import com.codeguard.repository.RepoRepository;
import com.codeguard.review.*;
import com.codeguard.testing.TestGapRecord;
import com.codeguard.testing.TestGapRecordRepository;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;

@RestController
@RequestMapping("/api/v1")
public class AnalyticsController {
    private final OrganizationService orgService;
    private final RepoRepository repoRepository;
    private final ReviewRepository reviewRepository;
    private final FindingRepository findingRepository;
    private final TechnicalDebtRecordRepository debtRepository;
    private final DependencyRecordRepository dependencyRepository;
    private final TestGapRecordRepository testGapRepository;
    private final AuditLogRepository auditLogRepository;

    public AnalyticsController(OrganizationService orgService,
                               RepoRepository repoRepository,
                               ReviewRepository reviewRepository,
                               FindingRepository findingRepository,
                               TechnicalDebtRecordRepository debtRepository,
                               DependencyRecordRepository dependencyRepository,
                               TestGapRecordRepository testGapRepository,
                               AuditLogRepository auditLogRepository) {
        this.orgService = orgService;
        this.repoRepository = repoRepository;
        this.reviewRepository = reviewRepository;
        this.findingRepository = findingRepository;
        this.debtRepository = debtRepository;
        this.dependencyRepository = dependencyRepository;
        this.testGapRepository = testGapRepository;
        this.auditLogRepository = auditLogRepository;
    }

    private List<UUID> resolveOrgIds(AuthenticatedUser user, UUID organizationId) {
        if (organizationId != null) {
            orgService.requireMembership(organizationId, user);
            return List.of(organizationId);
        }
        return orgService.getUserOrganizationIds(user.id());
    }

    @GetMapping("/analytics/dashboard")
    public Map<String, Object> dashboard(@AuthenticationPrincipal AuthenticatedUser user,
                                         @RequestParam(required = false) UUID organizationId) {
        List<UUID> orgIds = resolveOrgIds(user, organizationId);
        if (orgIds.isEmpty()) {
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("connectedRepositories", 0);
            empty.put("totalRepositories", 0);
            empty.put("totalReviews", 0);
            empty.put("openCritical", 0);
            empty.put("criticalFindings", 0);
            empty.put("highFindings", 0);
            empty.put("securityFindings", 0);
            empty.put("reviewSuccessRate", 0.0);
            empty.put("passRate", 0.0);
            empty.put("severityBreakdown", Map.of("CRITICAL", 0L, "HIGH", 0L, "MEDIUM", 0L, "LOW", 0L, "INFO", 0L));
            empty.put("qualityTrend", List.of());
            empty.put("recentReviews", List.of());
            empty.put("recentActivity", List.of());
            return empty;
        }
        List<RepoEntity> repos = repoRepository.findByOrganizationIdInOrderByUpdatedAtDesc(orgIds);
        List<Review> recentReviews = reviewRepository.findTop20ByOrganizationIdInOrderByCreatedAtDesc(orgIds);
        long totalReviews = reviewRepository.countByOrganizationIdIn(orgIds);
        long critical = findingRepository.countByOrganizationIdInAndSeverity(orgIds, Severity.CRITICAL);
        long high = findingRepository.countByOrganizationIdInAndSeverity(orgIds, Severity.HIGH);
        long medium = findingRepository.countByOrganizationIdInAndSeverity(orgIds, Severity.MEDIUM);
        long low = findingRepository.countByOrganizationIdInAndSeverity(orgIds, Severity.LOW);
        long info = findingRepository.countByOrganizationIdInAndSeverity(orgIds, Severity.INFO);

        List<Finding> secFindings = findingRepository.findByOrganizationIdInAndCategoryInOrderByCreatedAtDesc(
                orgIds, List.of(FindingCategory.SECURITY, FindingCategory.SECRET));

        long passedReviews = recentReviews.stream().filter(r -> r.getStatus() == ReviewStatus.COMPLETED).count();
        double successRate = recentReviews.isEmpty() ? 0.0 : Math.round((passedReviews * 100.0 / recentReviews.size()) * 10.0) / 10.0;

        Map<UUID, String> repoNames = new HashMap<>();
        repos.forEach(repo -> repoNames.put(repo.getId(), repo.getName()));

        List<Map<String, Object>> reviewSummaries = recentReviews.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("repositoryId", r.getRepositoryId());
            m.put("repositoryName", repoNames.getOrDefault(r.getRepositoryId(), "unknown"));
            m.put("status", r.getStatus());
            m.put("qualityScore", r.getQualityScore());
            m.put("qualityGateDecision", r.getQualityGateDecision());
            m.put("qualityGateStatus", r.getQualityGateDecision());
            m.put("criticalCount", r.getCriticalCount());
            m.put("highCount", r.getHighCount());
            m.put("createdAt", r.getCreatedAt());
            return m;
        }).toList();

        List<Map<String, Object>> qualityTrend = recentReviews.stream()
                .filter(r -> r.getQualityScore() != null && r.getCreatedAt() != null)
                .sorted(Comparator.comparing(Review::getCreatedAt))
                .map(r -> Map.<String, Object>of(
                        "label", repoNames.getOrDefault(r.getRepositoryId(), "review"),
                        "score", r.getQualityScore(),
                        "critical", r.getCriticalCount(),
                        "date", r.getCreatedAt().toString()
                )).toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("connectedRepositories", repos.size());
        result.put("totalRepositories", repos.size());
        result.put("totalReviews", totalReviews);
        result.put("openCritical", critical);
        result.put("criticalFindings", critical);
        result.put("highFindings", high);
        result.put("securityFindings", secFindings.size());
        result.put("reviewSuccessRate", successRate);
        result.put("passRate", successRate);
        result.put("severityBreakdown", Map.of(
                "CRITICAL", critical, "HIGH", high, "MEDIUM", medium, "LOW", low, "INFO", info));
        result.put("qualityTrend", qualityTrend);
        result.put("recentReviews", reviewSummaries);
        result.put("recentActivity", auditLogRepository.findTop20ByOrganizationIdInOrderByCreatedAtDesc(orgIds));
        return result;
    }

    @GetMapping("/security/summary")
    public Map<String, Object> securitySummary(@AuthenticationPrincipal AuthenticatedUser user,
                                               @RequestParam(required = false) UUID organizationId) {
        List<UUID> orgIds = resolveOrgIds(user, organizationId);
        if (orgIds.isEmpty()) {
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("total", 0);
            empty.put("totalFindings", 0);
            empty.put("critical", 0);
            empty.put("criticalCount", 0);
            empty.put("high", 0);
            empty.put("highCount", 0);
            empty.put("secrets", 0);
            empty.put("byOwasp", Map.of());
            return empty;
        }
        List<Finding> findings = findingRepository.findByOrganizationIdInAndCategoryInOrderByCreatedAtDesc(
                orgIds, List.of(FindingCategory.SECURITY, FindingCategory.SECRET));
        long critical = findings.stream().filter(f -> f.getSeverity() == Severity.CRITICAL).count();
        long high = findings.stream().filter(f -> f.getSeverity() == Severity.HIGH).count();
        long secrets = findings.stream().filter(f -> f.getCategory() == FindingCategory.SECRET).count();
        Map<String, Long> byOwasp = new LinkedHashMap<>();
        for (Finding f : findings) {
            String key = f.getOwaspCategory() != null ? f.getOwaspCategory() : "Uncategorized";
            byOwasp.merge(key, 1L, Long::sum);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", findings.size());
        result.put("totalFindings", findings.size());
        result.put("critical", critical);
        result.put("criticalCount", critical);
        result.put("high", high);
        result.put("highCount", high);
        result.put("secrets", secrets);
        result.put("byOwasp", byOwasp);
        return result;
    }

    @GetMapping("/security/findings")
    public List<Finding> securityFindings(@AuthenticationPrincipal AuthenticatedUser user,
                                          @RequestParam(required = false) UUID organizationId,
                                          @RequestParam(required = false) Severity severity,
                                          @RequestParam(required = false) FindingCategory category,
                                          @RequestParam(required = false) String cwe,
                                          @RequestParam(required = false) String owasp,
                                          @RequestParam(required = false) String search) {
        List<UUID> orgIds = resolveOrgIds(user, organizationId);
        if (orgIds.isEmpty()) return List.of();
        String q = (search == null || search.isBlank()) ? null : search.toLowerCase(Locale.ROOT);
        String cweFilter = (cwe == null || cwe.isBlank()) ? null : cwe.toLowerCase(Locale.ROOT);
        String owaspFilter = (owasp == null || owasp.isBlank()) ? null : owasp.toLowerCase(Locale.ROOT);

        return findingRepository.findByOrganizationIdInAndCategoryInOrderByCreatedAtDesc(
                        orgIds, List.of(FindingCategory.SECURITY, FindingCategory.SECRET)).stream()
                .filter(f -> severity == null || f.getSeverity() == severity)
                .filter(f -> category == null || f.getCategory() == category)
                .filter(f -> cweFilter == null
                        || (f.getCweId() != null && f.getCweId().toLowerCase(Locale.ROOT).contains(cweFilter)))
                .filter(f -> owaspFilter == null
                        || (f.getOwaspCategory() != null && f.getOwaspCategory().toLowerCase(Locale.ROOT).contains(owaspFilter)))
                .filter(f -> q == null
                        || (f.getTitle() != null && f.getTitle().toLowerCase(Locale.ROOT).contains(q))
                        || (f.getFilePath() != null && f.getFilePath().toLowerCase(Locale.ROOT).contains(q))
                        || (f.getRuleId() != null && f.getRuleId().toLowerCase(Locale.ROOT).contains(q)))
                .toList();
    }

    @GetMapping("/analytics/quality")
    public Map<String, Object> quality(@AuthenticationPrincipal AuthenticatedUser user,
                                       @RequestParam(required = false) UUID organizationId) {
        List<UUID> orgIds = resolveOrgIds(user, organizationId);
        if (orgIds.isEmpty()) return Map.of("reviews", List.of());
        return Map.of("reviews", reviewRepository.findTop20ByOrganizationIdInOrderByCreatedAtDesc(orgIds));
    }

    @GetMapping("/analytics/technical-debt")
    public List<TechnicalDebtRecord> technicalDebt(@AuthenticationPrincipal AuthenticatedUser user,
                                                   @RequestParam(required = false) UUID organizationId) {
        List<UUID> orgIds = resolveOrgIds(user, organizationId);
        if (orgIds.isEmpty()) return List.of();
        return debtRepository.findByOrganizationIdInOrderByRecordedAtDesc(orgIds);
    }

    @GetMapping("/analytics/architecture")
    public Map<String, Object> architecture(@AuthenticationPrincipal AuthenticatedUser user,
                                            @RequestParam(required = false) UUID organizationId) {
        List<UUID> orgIds = resolveOrgIds(user, organizationId);
        if (orgIds.isEmpty()) return Map.of("dependencies", List.of(), "circularCount", 0, "violationCount", 0, "testGaps", List.of());
        List<UUID> repoIds = repoRepository.findByOrganizationIdInOrderByUpdatedAtDesc(orgIds)
                .stream().map(RepoEntity::getId).toList();
        List<DependencyRecord> deps = repoIds.isEmpty() ? List.of() : dependencyRepository.findByRepositoryIdIn(repoIds);
        List<UUID> reviewIds = reviewRepository.findTop20ByOrganizationIdInOrderByCreatedAtDesc(orgIds)
                .stream().map(Review::getId).toList();
        List<TestGapRecord> gaps = reviewIds.isEmpty() ? List.of() : testGapRepository.findByReviewIdIn(reviewIds);
        return Map.of(
                "dependencies", deps,
                "circularCount", deps.stream().filter(DependencyRecord::isCircular).count(),
                "violationCount", deps.stream().filter(DependencyRecord::isViolation).count(),
                "testGaps", gaps
        );
    }
}
