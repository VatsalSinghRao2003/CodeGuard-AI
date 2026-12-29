package com.codeguard.review;

import com.codeguard.analysis.AnalysisModels.*;
import com.codeguard.analysis.CodeAnalysisPipeline;
import com.codeguard.analysis.LanguageDetector;
import com.codeguard.analysis.SafeZipExtractor;
import com.codeguard.analysis.SarifExporter;
import com.codeguard.architecture.DependencyRecord;
import com.codeguard.architecture.DependencyRecordRepository;
import com.codeguard.audit.AuditService;
import com.codeguard.auth.AuthenticatedUser;
import com.codeguard.common.ApiException;
import com.codeguard.common.ApiResponse;
import com.codeguard.common.Enums.*;
import com.codeguard.indexing.RepositoryChunk;
import com.codeguard.indexing.RepositoryChunkRepository;
import com.codeguard.notification.NotificationService;
import com.codeguard.organization.OrganizationService;
import com.codeguard.productionrisk.ProductionRiskScenario;
import com.codeguard.productionrisk.ProductionRiskScenarioRepository;
import com.codeguard.pullrequest.ChangedFile;
import com.codeguard.pullrequest.ChangedFileRepository;
import com.codeguard.pullrequest.PullRequest;
import com.codeguard.pullrequest.PullRequestRepository;
import com.codeguard.qualitygate.QualityGateService;
import com.codeguard.repository.RepoEntity;
import com.codeguard.repository.RepoRepository;
import com.codeguard.repository.RepoService;
import com.codeguard.testing.TestGapRecord;
import com.codeguard.testing.TestGapRecordRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.Executor;

@Service
public class ReviewService {
    private static final Logger log = LoggerFactory.getLogger(ReviewService.class);
    private static final int MAX_SNAPSHOT_FILE_CHARS = 250_000;
    private static final Set<ReviewStatus> CANCELLABLE_STATUSES = Set.of(
            ReviewStatus.QUEUED,
            ReviewStatus.VALIDATING,
            ReviewStatus.FETCHING,
            ReviewStatus.INDEXING,
            ReviewStatus.ANALYZING,
            ReviewStatus.AI_REVIEW,
            ReviewStatus.AGGREGATING
    );

    private final ReviewRepository reviewRepository;
    private final ReviewJobRepository jobRepository;
    private final FindingRepository findingRepository;
    private final AnalysisToolResultRepository toolResultRepository;
    private final ReviewFeedbackRepository feedbackRepository;
    private final TechnicalDebtRecordRepository debtRepository;
    private final ReviewFileSnapshotRepository snapshotRepository;
    private final RepositoryChunkRepository chunkRepository;
    private final DependencyRecordRepository dependencyRepository;
    private final ProductionRiskScenarioRepository riskRepository;
    private final TestGapRecordRepository testGapRepository;
    private final PullRequestRepository pullRequestRepository;
    private final ChangedFileRepository changedFileRepository;
    private final RepoService repoService;
    private final RepoRepository repoRepository;
    private final OrganizationService orgService;
    private final QualityGateService qualityGateService;
    private final SafeZipExtractor zipExtractor;
    private final CodeAnalysisPipeline pipeline;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final ReportExportService reportExportService;
    private final SarifExporter sarifExporter;
    private final LanguageDetector languageDetector;
    private final ObjectMapper objectMapper;
    private final Executor reviewTaskExecutor;
    private final TransactionTemplate requiresNewTx;

    public ReviewService(ReviewRepository reviewRepository,
                         ReviewJobRepository jobRepository,
                         FindingRepository findingRepository,
                         AnalysisToolResultRepository toolResultRepository,
                         ReviewFeedbackRepository feedbackRepository,
                         TechnicalDebtRecordRepository debtRepository,
                         ReviewFileSnapshotRepository snapshotRepository,
                         RepositoryChunkRepository chunkRepository,
                         DependencyRecordRepository dependencyRepository,
                         ProductionRiskScenarioRepository riskRepository,
                         TestGapRecordRepository testGapRepository,
                         PullRequestRepository pullRequestRepository,
                         ChangedFileRepository changedFileRepository,
                         RepoService repoService,
                         RepoRepository repoRepository,
                         OrganizationService orgService,
                         QualityGateService qualityGateService,
                         SafeZipExtractor zipExtractor,
                         CodeAnalysisPipeline pipeline,
                         AuditService auditService,
                         NotificationService notificationService,
                         ReportExportService reportExportService,
                         SarifExporter sarifExporter,
                         LanguageDetector languageDetector,
                         ObjectMapper objectMapper,
                         @Qualifier("reviewTaskExecutor") Executor reviewTaskExecutor,
                         PlatformTransactionManager transactionManager) {
        this.reviewRepository = reviewRepository;
        this.jobRepository = jobRepository;
        this.findingRepository = findingRepository;
        this.toolResultRepository = toolResultRepository;
        this.feedbackRepository = feedbackRepository;
        this.debtRepository = debtRepository;
        this.snapshotRepository = snapshotRepository;
        this.chunkRepository = chunkRepository;
        this.dependencyRepository = dependencyRepository;
        this.riskRepository = riskRepository;
        this.testGapRepository = testGapRepository;
        this.pullRequestRepository = pullRequestRepository;
        this.changedFileRepository = changedFileRepository;
        this.repoService = repoService;
        this.repoRepository = repoRepository;
        this.orgService = orgService;
        this.qualityGateService = qualityGateService;
        this.zipExtractor = zipExtractor;
        this.pipeline = pipeline;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.reportExportService = reportExportService;
        this.sarifExporter = sarifExporter;
        this.languageDetector = languageDetector;
        this.objectMapper = objectMapper;
        this.reviewTaskExecutor = reviewTaskExecutor;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public record SnippetFileInput(String path, String content) {}
    public record CreateReviewRequest(
            UUID organizationId,
            UUID repositoryId,
            String repositoryName,
            String title,
            List<SnippetFileInput> files
    ) {}
    public record FeedbackRequest(UUID findingId, String action, String comment) {}

    @Transactional
    public Review submitSnippetReview(AuthenticatedUser user, CreateReviewRequest req) {
        if (req.files() == null || req.files().isEmpty()) {
            throw ApiException.badRequest("At least one source file is required for review");
        }
        RepoEntity repo = resolveOrCreateRepo(user, req.organizationId(), req.repositoryId(),
                req.repositoryName() != null && !req.repositoryName().isBlank() ? req.repositoryName() : "snippet-review",
                "SNIPPET");

        List<SourceFile> sources = req.files().stream()
                .filter(f -> f.path() != null && !f.path().isBlank() && f.content() != null)
                .map(f -> {
                    String safePath = f.path().replace("\\", "/").replaceAll("^/+", "");
                    String lang = languageDetector.detect(safePath);
                    return new SourceFile(safePath, f.content(), lang, SafeZipExtractor.countLines(f.content()));
                })
                .toList();

        if (sources.isEmpty()) {
            throw ApiException.badRequest("No valid source files supplied");
        }

        return executeReview(user, repo, null, ReviewSourceType.SNIPPET, sources, null);
    }

    public Review submitAsyncSnippetReview(AuthenticatedUser user, CreateReviewRequest req) {
        if (req.files() == null || req.files().isEmpty()) {
            throw ApiException.badRequest("At least one source file is required for review");
        }
        List<SourceFile> sources = req.files().stream()
                .filter(f -> f.path() != null && !f.path().isBlank() && f.content() != null)
                .map(f -> {
                    String safePath = f.path().replace("\\", "/").replaceAll("^/+", "");
                    String lang = languageDetector.detect(safePath);
                    return new SourceFile(safePath, f.content(), lang, SafeZipExtractor.countLines(f.content()));
                })
                .toList();

        if (sources.isEmpty()) {
            throw ApiException.badRequest("No valid source files supplied");
        }

        RepoEntity repo = requiresNewTx.execute(status -> resolveOrCreateRepo(
                user, req.organizationId(), req.repositoryId(),
                req.repositoryName() != null && !req.repositoryName().isBlank() ? req.repositoryName() : "snippet-review",
                "SNIPPET"));

        record QueuedPair(Review review, ReviewJob job) {}
        QueuedPair queued = requiresNewTx.execute(status -> {
            Review r = new Review();
            r.setOrganizationId(repo.getOrganizationId());
            r.setRepositoryId(repo.getId());
            r.setTriggeredBy(user.id());
            r.setSourceType(ReviewSourceType.SNIPPET);
            r.setStatus(ReviewStatus.QUEUED);
            r.setProgressPercent(0);
            r.setCurrentStage("QUEUED");
            r = reviewRepository.save(r);

            ReviewJob j = new ReviewJob();
            j.setReviewId(r.getId());
            j.setStatus(ReviewStatus.QUEUED);
            j.setAttemptCount(0);
            j.setIdempotencyKey(r.getId().toString());
            j = jobRepository.save(j);

            auditService.record(repo.getOrganizationId(), user.id(), user.email(),
                    "REVIEW_QUEUED", "REVIEW", r.getId().toString(),
                    "Queued async review job=" + j.getId(), null);
            return new QueuedPair(r, j);
        });

        final UUID reviewId = queued.review().getId();
        final UUID jobId = queued.job().getId();
        final String repoFullName = repo.getFullName();
        final String repoName = repo.getName();
        final UUID repoId = repo.getId();
        final UUID orgId = repo.getOrganizationId();
        final String primaryLangFallback = repo.getPrimaryLanguage();

        reviewTaskExecutor.execute(() -> runAsyncReview(
                reviewId, jobId, orgId, repoId, repoName, repoFullName, primaryLangFallback, user, sources));

        return queued.review();
    }

    private void runAsyncReview(UUID reviewId,
                                UUID jobId,
                                UUID orgId,
                                UUID repoId,
                                String repoName,
                                String repoFullName,
                                String primaryLangFallback,
                                AuthenticatedUser user,
                                List<SourceFile> sources) {
        long startMs = System.currentTimeMillis();
        Boolean started = requiresNewTx.execute(status -> {
            Review r = reviewRepository.findById(reviewId).orElse(null);
            ReviewJob j = jobRepository.findById(jobId).orElse(null);
            if (r == null || j == null || r.getStatus() == ReviewStatus.CANCELLED || j.getStatus() == ReviewStatus.CANCELLED) {
                return false;
            }
            Instant now = Instant.now();
            r.setStatus(ReviewStatus.ANALYZING);
            r.setProgressPercent(25);
            r.setCurrentStage("ANALYZING");
            r.setStartedAt(now);
            reviewRepository.save(r);

            j.setStatus(ReviewStatus.ANALYZING);
            j.setAttemptCount(j.getAttemptCount() + 1);
            j.setLockedAt(now);
            jobRepository.save(j);
            return true;
        });

        if (!Boolean.TRUE.equals(started)) {
            return;
        }

        try {
            AnalysisBundle bundle = pipeline.run(repoFullName, sources, null);
            requiresNewTx.executeWithoutResult(status -> {
                Review r = reviewRepository.findById(reviewId).orElse(null);
                ReviewJob j = jobRepository.findById(jobId).orElse(null);
                if (r == null || j == null || r.getStatus() == ReviewStatus.CANCELLED || j.getStatus() == ReviewStatus.CANCELLED) {
                    return;
                }
                persistAnalysisBundle(r, j, orgId, repoId, repoName, primaryLangFallback, user, bundle, startMs);
            });
        } catch (Exception e) {
            log.error("Async review execution failed for reviewId={}", reviewId, e);
            markReviewFailed(reviewId, jobId, e.getMessage(), startMs);
        }
    }

    @Transactional
    public Review cancelReview(UUID reviewId, AuthenticatedUser user) {
        Review review = requireAccess(reviewId, user);
        if (!CANCELLABLE_STATUSES.contains(review.getStatus())) {
            throw ApiException.conflict("Cannot cancel review in status " + review.getStatus());
        }
        Instant now = Instant.now();
        review.setStatus(ReviewStatus.CANCELLED);
        review.setCurrentStage("CANCELLED");
        review.setCompletedAt(now);
        if (review.getStartedAt() != null) {
            review.setDurationMs(now.toEpochMilli() - review.getStartedAt().toEpochMilli());
        }
        review = reviewRepository.save(review);

        jobRepository.findByReviewId(reviewId).ifPresent(job -> {
            job.setStatus(ReviewStatus.CANCELLED);
            job.setLockedAt(null);
            job.setLastError("Cancelled by user " + user.email());
            jobRepository.save(job);
        });

        auditService.record(review.getOrganizationId(), user.id(), user.email(),
                "REVIEW_CANCELLED", "REVIEW", reviewId.toString(),
                "Review cancelled by user", null);
        return review;
    }

    public Map<String, Object> getJobStatus(UUID reviewId, AuthenticatedUser user) {
        Review review = requireAccess(reviewId, user);
        ReviewJob job = jobRepository.findByReviewId(reviewId).orElse(null);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("reviewId", review.getId());
        m.put("jobId", job == null ? null : job.getId());
        m.put("status", job == null ? review.getStatus() : job.getStatus());
        m.put("progress", review.getProgressPercent());
        m.put("progressPercent", review.getProgressPercent());
        m.put("currentStage", review.getCurrentStage() == null ? "" : review.getCurrentStage());
        m.put("attempts", job == null ? 0 : job.getAttemptCount());
        m.put("maxAttempts", job == null ? 0 : job.getMaxAttempts());
        m.put("lockedAt", job == null ? null : job.getLockedAt());
        m.put("lastError", job == null ? review.getErrorMessage() : job.getLastError());
        m.put("createdAt", job == null ? review.getCreatedAt() : job.getCreatedAt());
        m.put("updatedAt", job == null ? review.getUpdatedAt() : job.getUpdatedAt());
        return m;
    }

    @Transactional
    public Review submitZipReview(AuthenticatedUser user, UUID organizationId, String repositoryName, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("ZIP file is required");
        }
        String original = file.getOriginalFilename() == null ? "repository.zip" : file.getOriginalFilename();
        if (!original.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            throw ApiException.badRequest("Only .zip archives are supported");
        }

        String repoName = (repositoryName != null && !repositoryName.isBlank())
                ? repositoryName.trim()
                : original.replaceFirst("\\.zip$", "");
        RepoEntity repo = resolveOrCreateRepo(user, organizationId, null, repoName, "ZIP_UPLOAD");

        Path workspace = zipExtractor.createTempWorkspace();
        try {
            List<SourceFile> sources = zipExtractor.extractZipToWorkspace(file.getInputStream(), workspace);
            if (sources.isEmpty()) {
                throw ApiException.badRequest("No supported source files found inside ZIP archive");
            }
            return executeReview(user, repo, null, ReviewSourceType.ZIP_UPLOAD, sources, workspace);
        } catch (IOException e) {
            throw ApiException.badRequest("Failed to read uploaded ZIP archive: " + e.getMessage());
        } finally {
            zipExtractor.cleanup(workspace);
        }
    }

    @Transactional
    public Review recheckReview(UUID reviewId, AuthenticatedUser user) {
        Review existing = requireAccess(reviewId, user);
        RepoEntity repo = repoService.requireAccess(existing.getRepositoryId(), user);
        List<ReviewFileSnapshot> snapshots = snapshotRepository.findByReviewIdOrderByFilePathAsc(reviewId);
        if (snapshots.isEmpty()) {
            throw ApiException.badRequest("No stored file snapshots available for recheck");
        }
        List<SourceFile> sources = snapshots.stream()
                .map(s -> new SourceFile(s.getFilePath(), s.getContent(), s.getLanguage(), s.getLineCount()))
                .toList();
        return executeReview(user, repo, existing.getPullRequestId(), existing.getSourceType(), sources, null);
    }

    @Transactional
    public Review triggerRepositoryScan(UUID repoId, AuthenticatedUser user) {
        RepoEntity repo = repoService.requireAccess(repoId, user);
        List<Review> existing = reviewRepository.findByRepositoryIdOrderByCreatedAtDesc(repoId);
        if (!existing.isEmpty()) {
            return recheckReview(existing.get(0).getId(), user);
        }
        throw ApiException.badRequest("Repository has no uploaded source snapshot yet. Upload a ZIP archive or submit a code snippet first.");
    }

    @Transactional
    public Review triggerPullRequestReview(UUID prId, AuthenticatedUser user) {
        PullRequest pr = pullRequestRepository.findById(prId)
                .orElseThrow(() -> ApiException.notFound("Pull request not found"));
        RepoEntity repo = repoService.requireAccess(pr.getRepositoryId(), user);

        List<ChangedFile> changedFiles = changedFileRepository.findByPullRequestId(prId);
        List<SourceFile> sources = changedFiles.stream()
                .filter(cf -> cf.getFilePath() != null && !cf.getFilePath().isBlank()
                        && cf.getPatchContent() != null && !cf.getPatchContent().isBlank())
                .map(cf -> {
                    String safePath = cf.getFilePath().replace("\\", "/").replaceAll("^/+", "");
                    String lang = (cf.getLanguage() != null && !cf.getLanguage().isBlank())
                            ? cf.getLanguage().trim().toLowerCase(Locale.ROOT)
                            : languageDetector.detect(safePath);
                    return new SourceFile(safePath, cf.getPatchContent(), lang,
                            SafeZipExtractor.countLines(cf.getPatchContent()));
                })
                .toList();

        if (sources.isEmpty()) {
            throw ApiException.badRequest("Pull request has no stored changed file patches to analyze.");
        }

        return executeReview(user, repo, pr.getId(), ReviewSourceType.GITHUB_PR, sources, null);
    }

    private Review executeReview(AuthenticatedUser user,
                                 RepoEntity repo,
                                 UUID pullRequestId,
                                 ReviewSourceType sourceType,
                                 List<SourceFile> sources,
                                 Path workspaceDir) {
        long startMs = System.currentTimeMillis();
        Review review = new Review();
        review.setOrganizationId(repo.getOrganizationId());
        review.setRepositoryId(repo.getId());
        review.setPullRequestId(pullRequestId);
        review.setTriggeredBy(user.id());
        review.setSourceType(sourceType);
        review.setStatus(ReviewStatus.ANALYZING);
        review.setProgressPercent(25);
        review.setCurrentStage("ANALYZING");
        review.setStartedAt(Instant.now());
        review = reviewRepository.save(review);

        ReviewJob job = new ReviewJob();
        job.setReviewId(review.getId());
        job.setStatus(ReviewStatus.ANALYZING);
        job.setAttemptCount(1);
        job.setIdempotencyKey(review.getId().toString());
        job.setLockedAt(Instant.now());
        job = jobRepository.save(job);

        try {
            AnalysisBundle bundle = pipeline.run(repo.getFullName(), sources, workspaceDir);
            return persistAnalysisBundle(review, job, repo.getOrganizationId(), repo.getId(),
                    repo.getName(), repo.getPrimaryLanguage(), user, bundle, startMs);
        } catch (Exception e) {
            log.error("Review execution failed for reviewId={}", review.getId(), e);
            markReviewFailed(review.getId(), job.getId(), e.getMessage(), startMs);
            throw ApiException.badRequest("Review failed: " + e.getMessage());
        }
    }

    private void markReviewFailed(UUID reviewId, UUID jobId, String errorMessage, long startMs) {
        String safeMsg = errorMessage == null ? "Unknown review execution error" : errorMessage;
        long durationMs = Math.max(0L, System.currentTimeMillis() - startMs);
        Instant now = Instant.now();
        requiresNewTx.executeWithoutResult(status -> {
            reviewRepository.findById(reviewId).ifPresent(r -> {
                if (r.getStatus() != ReviewStatus.CANCELLED) {
                    r.setStatus(ReviewStatus.FAILED);
                    r.setCurrentStage("FAILED");
                    r.setErrorMessage(safeMsg);
                    r.setCompletedAt(now);
                    r.setDurationMs(durationMs);
                    reviewRepository.save(r);
                }
            });
            if (jobId != null) {
                jobRepository.findById(jobId).ifPresent(j -> {
                    if (j.getStatus() != ReviewStatus.CANCELLED) {
                        j.setStatus(ReviewStatus.FAILED);
                        j.setLockedAt(null);
                        j.setLastError(safeMsg);
                        jobRepository.save(j);
                    }
                });
            }
        });
    }

    private Review persistAnalysisBundle(Review review,
                                         ReviewJob job,
                                         UUID organizationId,
                                         UUID repositoryId,
                                         String repoName,
                                         String primaryLanguageFallback,
                                         AuthenticatedUser user,
                                         AnalysisBundle bundle,
                                         long startMs) {
        try {
            // Persist file snapshots for Monaco workspace
            for (SourceFile sf : bundle.files()) {
                ReviewFileSnapshot snap = new ReviewFileSnapshot();
                snap.setReviewId(review.getId());
                snap.setFilePath(sf.path());
                snap.setLanguage(sf.language());
                snap.setLineCount(sf.lineCount());
                snap.setContent(sf.content().length() > MAX_SNAPSHOT_FILE_CHARS
                        ? sf.content().substring(0, MAX_SNAPSHOT_FILE_CHARS)
                        : sf.content());
                snapshotRepository.save(snap);
            }

            // Persist findings and count severities
            int critical = 0, high = 0, medium = 0, low = 0, info = 0;
            boolean hasSecret = false, hasBreakingApi = false;
            boolean hasDeterministicCritHigh = false;
            int aiCritHigh = 0;

            for (NormalizedFinding nf : bundle.findings()) {
                Finding f = new Finding();
                f.setReviewId(review.getId());
                f.setRepositoryId(repositoryId);
                f.setOrganizationId(organizationId);
                f.setRuleId(nf.ruleId());
                f.setFingerprint(nf.fingerprint());
                f.setTitle(nf.title());
                f.setCategory(nf.category());
                f.setSeverity(nf.severity());
                f.setFilePath(nf.filePath());
                f.setStartLine(Math.max(1, nf.startLine()));
                f.setEndLine(Math.max(Math.max(1, nf.startLine()), nf.endLine()));
                f.setEvidence(nf.evidence());
                f.setCodeSnippet(nf.codeSnippet());
                f.setDescription(nf.description());
                f.setImpact(nf.impact());
                f.setRemediation(nf.remediation());
                f.setSuggestedFix(nf.suggestedFix());
                f.setToolSource(nf.toolSource());
                f.setVerificationStatus(nf.verificationStatus());
                f.setConfidence(nf.confidence());
                f.setCweId(nf.cweId());
                f.setOwaspCategory(nf.owaspCategory());
                f.setStatus(FindingStatus.OPEN);
                f.setAiGenerated(nf.aiGenerated());
                findingRepository.save(f);

                switch (nf.severity()) {
                    case CRITICAL -> {
                        critical++;
                        if (nf.aiGenerated()) aiCritHigh++; else hasDeterministicCritHigh = true;
                    }
                    case HIGH -> {
                        high++;
                        if (nf.aiGenerated()) aiCritHigh++; else hasDeterministicCritHigh = true;
                    }
                    case MEDIUM -> medium++;
                    case LOW -> low++;
                    case INFO -> info++;
                }
                if (nf.category() == FindingCategory.SECRET) hasSecret = true;
                if (nf.category() == FindingCategory.API_COMPATIBILITY) hasBreakingApi = true;
            }

            // Persist tool reports
            boolean anyToolFailed = false;
            for (ToolExecutionReport tr : bundle.toolReports()) {
                AnalysisToolResult atr = new AnalysisToolResult();
                atr.setReviewId(review.getId());
                atr.setToolName(tr.toolName());
                atr.setLanguage(tr.language());
                atr.setStatus(tr.status());
                atr.setFindingsCount(tr.findingsCount());
                atr.setDurationMs(tr.durationMs());
                atr.setVersionInfo(tr.versionInfo());
                atr.setDetails(tr.details());
                toolResultRepository.save(atr);
                if (tr.status() == ToolStatus.FAILED) anyToolFailed = true;
            }

            // Persist repository chunks
            for (ExtractedChunk ec : bundle.chunks()) {
                RepositoryChunk chunk = new RepositoryChunk();
                chunk.setOrganizationId(organizationId);
                chunk.setRepositoryId(repositoryId);
                chunk.setFilePath(ec.filePath());
                chunk.setSymbolName(ec.symbolName());
                chunk.setChunkType(ec.chunkType());
                chunk.setStartLine(ec.startLine());
                chunk.setEndLine(ec.endLine());
                chunk.setContent(ec.content());
                chunk.setLanguage(ec.language());
                chunk.setContentHash(ec.contentHash());
                chunkRepository.save(chunk);
            }

            // Persist dependencies
            for (ExtractedDependency dep : bundle.dependencies()) {
                DependencyRecord dr = new DependencyRecord();
                dr.setRepositoryId(repositoryId);
                dr.setReviewId(review.getId());
                dr.setSourceModule(dep.sourceModule());
                dr.setTargetModule(dep.targetModule());
                dr.setDependencyType(dep.dependencyType());
                dr.setCircular(dep.isCircular());
                dr.setViolation(dep.isViolation());
                dr.setViolationNote(dep.violationNote());
                dependencyRepository.save(dr);
            }

            // Persist production risk scenarios
            for (ExtractedRiskScenario rs : bundle.riskScenarios()) {
                ProductionRiskScenario prs = new ProductionRiskScenario();
                prs.setReviewId(review.getId());
                prs.setScenario(rs.scenario());
                prs.setAffectedComponent(rs.affectedComponent());
                prs.setSeverity(rs.severity().name());
                prs.setEvidence(rs.evidence());
                prs.setPotentialImpact(rs.potentialImpact());
                prs.setMitigation(rs.mitigation());
                prs.setVerificationStatus(rs.verificationStatus());
                riskRepository.save(prs);
            }

            // Persist test gaps
            for (ExtractedTestGap tg : bundle.testGaps()) {
                TestGapRecord tgr = new TestGapRecord();
                tgr.setReviewId(review.getId());
                tgr.setFilePath(tg.filePath());
                tgr.setSymbolName(tg.symbolName());
                tgr.setGapType(tg.gapType());
                tgr.setRiskLevel(tg.riskLevel().name());
                tgr.setDescription(tg.description());
                tgr.setSuggestedTest(tg.suggestedTest());
                testGapRepository.save(tgr);
            }

            // Persist technical debt metrics
            for (DebtModuleMetric dm : bundle.debtModules()) {
                TechnicalDebtRecord tdr = new TechnicalDebtRecord();
                tdr.setOrganizationId(organizationId);
                tdr.setRepositoryId(repositoryId);
                tdr.setReviewId(review.getId());
                tdr.setModuleName(dm.moduleName());
                tdr.setComplexityScore(dm.complexityScore());
                tdr.setDuplicationCount(dm.duplicationCount());
                tdr.setMaintainabilityIdx(dm.maintainabilityIdx());
                tdr.setIssueCount(dm.issueCount());
                tdr.setEstimatedHours(dm.estimatedHours());
                debtRepository.save(tdr);
            }

            int totalLines = bundle.files().stream().mapToInt(SourceFile::lineCount).sum();
            int qualityScore = calculateScore(critical, high, medium, low);
            boolean onlyAiCritHigh = aiCritHigh > 0 && !hasDeterministicCritHigh;

            QualityGateService.QualityGateResult gate = qualityGateService.evaluate(
                    organizationId, critical, high, medium, hasSecret, hasBreakingApi, onlyAiCritHigh);

            long durationMs = System.currentTimeMillis() - startMs;
            review.setFilesAnalyzed(bundle.files().size());
            review.setLinesAnalyzed(totalLines);
            review.setCriticalCount(critical);
            review.setHighCount(high);
            review.setMediumCount(medium);
            review.setLowCount(low);
            review.setInfoCount(info);
            review.setQualityScore(qualityScore);
            review.setQualityGateDecision(gate.decision());
            review.setQualityGateReason(gate.reason());
            review.setPolicyVersion(gate.policyVersion());
            review.setAiProviderUsed(bundle.aiProviderUsed());
            review.setAiStatus(bundle.aiStatus());
            review.setDurationMs(durationMs);
            review.setCompletedAt(Instant.now());
            review.setProgressPercent(100);
            review.setCurrentStage("COMPLETED");
            review.setStatus(anyToolFailed ? ReviewStatus.PARTIALLY_COMPLETED : ReviewStatus.COMPLETED);
            review.setSummary(String.format(
                    "Analyzed %d file(s) (%d lines). Found %d critical, %d high, %d medium, %d low, %d info findings. Quality Gate: %s.",
                    bundle.files().size(), totalLines, critical, high, medium, low, info, gate.decision()));
            review = reviewRepository.save(review);

            job.setStatus(review.getStatus());
            job.setLockedAt(null);
            jobRepository.save(job);

            // Update repo metadata
            String primaryLang = bundle.languagesDetected().entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey)
                    .orElse(primaryLanguageFallback);
            String langJson = objectMapper.writeValueAsString(bundle.languagesDetected());
            repoService.markScanned(repositoryId, primaryLang, langJson);

            auditService.record(organizationId, user.id(), user.email(),
                    "REVIEW_COMPLETED", "REVIEW", review.getId().toString(),
                    "Review completed with gate=" + gate.decision() + ", score=" + qualityScore, null);

            if (critical > 0 || gate.decision() == QualityGateDecision.BLOCK) {
                notificationService.notifyUser(user.id(), organizationId,
                        "Quality Gate " + gate.decision() + ": " + repoName,
                        critical + " critical and " + high + " high finding(s) detected.",
                        "CRITICAL_FINDING", "/reviews/" + review.getId());
            } else {
                notificationService.notifyUser(user.id(), organizationId,
                        "Review completed: " + repoName,
                        "Quality score " + qualityScore + "/100 (" + gate.decision() + ").",
                        "REVIEW_COMPLETED", "/reviews/" + review.getId());
            }
            return review;
        } catch (Exception e) {
            throw new IllegalStateException("Failed persisting review results: " + e.getMessage(), e);
        }
    }

    private RepoEntity resolveOrCreateRepo(AuthenticatedUser user, UUID orgId, UUID repoId, String name, String provider) {
        if (repoId != null) {
            return repoService.requireAccess(repoId, user);
        }
        UUID resolvedOrg = orgId != null ? orgId : orgService.resolveDefaultOrganizationId(user);
        orgService.requireMembership(resolvedOrg, user);
        return repoRepository.findByOrganizationIdAndFullName(resolvedOrg, name)
                .orElseGet(() -> repoService.create(user, new RepoService.CreateRepoRequest(
                        resolvedOrg, name, name, provider, null, "main", null,
                        "Auto-created from " + provider + " submission", "PRIVATE")));
    }

    private int calculateScore(int critical, int high, int medium, int low) {
        int penalty = critical * 20 + high * 10 + medium * 3 + low;
        return Math.max(0, Math.min(100, 100 - penalty));
    }

    public Review requireAccess(UUID reviewId, AuthenticatedUser user) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> ApiException.notFound("Review not found"));
        orgService.requireMembership(review.getOrganizationId(), user);
        return review;
    }

    public ApiResponse.PageResult<Map<String, Object>> listReviews(AuthenticatedUser user,
                                                                   int page,
                                                                   int size,
                                                                   UUID organizationId,
                                                                   ReviewStatus status) {
        List<UUID> orgIds;
        if (organizationId != null) {
            orgService.requireMembership(organizationId, user);
            orgIds = List.of(organizationId);
        } else {
            orgIds = orgService.getUserOrganizationIds(user.id());
        }
        if (orgIds.isEmpty()) {
            return new ApiResponse.PageResult<>(List.of(), page, size, 0, 0);
        }
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100));
        Page<Review> result = (status != null)
                ? reviewRepository.findByOrganizationIdInAndStatusOrderByCreatedAtDesc(orgIds, status, pageable)
                : reviewRepository.findByOrganizationIdInOrderByCreatedAtDesc(orgIds, pageable);
        Map<UUID, String> repoNames = new HashMap<>();
        for (Review r : result.getContent()) {
            repoNames.computeIfAbsent(r.getRepositoryId(),
                    id -> repoRepository.findById(id).map(RepoEntity::getName).orElse("unknown"));
        }
        List<Map<String, Object>> items = result.getContent().stream()
                .map(r -> toReviewSummary(r, repoNames.getOrDefault(r.getRepositoryId(), "unknown")))
                .toList();
        return new ApiResponse.PageResult<>(items, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    public List<Map<String, Object>> listReviewsForRepository(UUID repoId, AuthenticatedUser user) {
        RepoEntity repo = repoService.requireAccess(repoId, user);
        return reviewRepository.findByRepositoryIdOrderByCreatedAtDesc(repoId).stream()
                .map(r -> toReviewSummary(r, repo.getName()))
                .toList();
    }

    private Map<String, Object> toReviewSummary(Review r, String repositoryName) {
        int totalFindings = r.getCriticalCount() + r.getHighCount() + r.getMediumCount()
                + r.getLowCount() + r.getInfoCount();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("organizationId", r.getOrganizationId());
        m.put("repositoryId", r.getRepositoryId());
        m.put("repositoryName", repositoryName);
        m.put("pullRequestId", r.getPullRequestId());
        m.put("sourceType", r.getSourceType());
        m.put("status", r.getStatus());
        m.put("qualityScore", r.getQualityScore());
        m.put("qualityGateDecision", r.getQualityGateDecision());
        m.put("qualityGateStatus", r.getQualityGateDecision());
        m.put("filesAnalyzed", r.getFilesAnalyzed());
        m.put("filesCount", r.getFilesAnalyzed());
        m.put("criticalCount", r.getCriticalCount());
        m.put("highCount", r.getHighCount());
        m.put("mediumCount", r.getMediumCount());
        m.put("lowCount", r.getLowCount());
        m.put("infoCount", r.getInfoCount());
        m.put("findingsCount", totalFindings);
        m.put("aiStatus", r.getAiStatus());
        m.put("aiProviderUsed", r.getAiProviderUsed());
        m.put("durationMs", r.getDurationMs());
        m.put("createdAt", r.getCreatedAt());
        m.put("completedAt", r.getCompletedAt());
        return m;
    }

    public Map<String, Object> getDetail(UUID reviewId, AuthenticatedUser user) {
        Review r = requireAccess(reviewId, user);
        String repoName = repoRepository.findById(r.getRepositoryId()).map(RepoEntity::getName).orElse("unknown");
        List<AnalysisToolResult> tools = toolResultRepository.findByReviewId(reviewId);
        List<Finding> findings = findingRepository.findByReviewIdOrderBySeverityAscStartLineAsc(reviewId);

        long backdoorCount = findings.stream()
                .filter(f -> f.getRuleId() != null && f.getRuleId().startsWith("BACKDOOR-")).count();
        long loopholeCount = findings.stream()
                .filter(f -> f.getRuleId() != null && f.getRuleId().startsWith("LOOPHOLE-")).count();
        long optimizationCount = findings.stream()
                .filter(f -> f.getCategory() == FindingCategory.PERFORMANCE).count();
        long suggestionsCount = findings.stream()
                .filter(f -> (f.getSuggestedFix() != null && !f.getSuggestedFix().isBlank())
                        || (f.getRemediation() != null && !f.getRemediation().isBlank())).count();

        int perfPenalty = 0;
        int gainPoints = 0;
        for (Finding f : findings) {
            if (f.getCategory() == FindingCategory.PERFORMANCE) {
                switch (f.getSeverity()) {
                    case CRITICAL -> { perfPenalty += 18; gainPoints += 15; }
                    case HIGH -> { perfPenalty += 12; gainPoints += 10; }
                    case MEDIUM -> { perfPenalty += 6; gainPoints += 5; }
                    case LOW -> { perfPenalty += 2; gainPoints += 2; }
                    default -> {}
                }
            }
        }
        int optimizationScore = Math.max(0, 100 - perfPenalty);
        int estimatedOptimizationGainPct = Math.min(60, gainPoints);

        String securityGrade;
        if (backdoorCount > 0 || r.getCriticalCount() >= 2) {
            securityGrade = "F";
        } else if (r.getCriticalCount() == 1 || loopholeCount >= 3) {
            securityGrade = "D";
        } else if (r.getHighCount() >= 3 || loopholeCount >= 1) {
            securityGrade = "C";
        } else if (r.getHighCount() >= 1) {
            securityGrade = "B";
        } else {
            securityGrade = "A";
        }

        Map<String, Object> insights = new LinkedHashMap<>();
        insights.put("backdoorCount", backdoorCount);
        insights.put("loopholeCount", loopholeCount);
        insights.put("optimizationCount", optimizationCount);
        insights.put("suggestionsCount", suggestionsCount);
        insights.put("optimizationScore", optimizationScore);
        insights.put("estimatedOptimizationGainPct", estimatedOptimizationGainPct);
        insights.put("securityGrade", securityGrade);

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("review", r);
        map.put("repositoryName", repoName);
        map.put("toolResults", tools);
        map.put("insights", insights);
        return map;
    }

    public List<Finding> getFindings(UUID reviewId, AuthenticatedUser user, Severity severity,
                                     FindingCategory category, String search) {
        requireAccess(reviewId, user);
        String q = (search == null || search.isBlank()) ? null : search.toLowerCase(Locale.ROOT);
        return findingRepository.findByReviewIdOrderBySeverityAscStartLineAsc(reviewId).stream()
                .filter(f -> severity == null || f.getSeverity() == severity)
                .filter(f -> category == null || f.getCategory() == category)
                .filter(f -> q == null
                        || (f.getTitle() != null && f.getTitle().toLowerCase(Locale.ROOT).contains(q))
                        || (f.getFilePath() != null && f.getFilePath().toLowerCase(Locale.ROOT).contains(q))
                        || (f.getRuleId() != null && f.getRuleId().toLowerCase(Locale.ROOT).contains(q))
                        || (f.getCweId() != null && f.getCweId().toLowerCase(Locale.ROOT).contains(q))
                        || (f.getOwaspCategory() != null && f.getOwaspCategory().toLowerCase(Locale.ROOT).contains(q)))
                .toList();
    }

    public List<ReviewFileSnapshot> getFileSnapshots(UUID reviewId, AuthenticatedUser user) {
        requireAccess(reviewId, user);
        return snapshotRepository.findByReviewIdOrderByFilePathAsc(reviewId);
    }

    @Transactional
    public Map<String, Object> deleteFileSnapshots(UUID reviewId, AuthenticatedUser user) {
        Review review = requireAccess(reviewId, user);
        orgService.requireRole(review.getOrganizationId(), user, Set.of(Role.ORGANIZATION_ADMIN, Role.DEVELOPER));
        long deleted = snapshotRepository.deleteByReviewId(reviewId);
        auditService.record(review.getOrganizationId(), user.id(), user.email(),
                "SNAPSHOTS_DELETED", "REVIEW", reviewId.toString(),
                "Deleted " + deleted + " source snapshot(s) for privacy/retention compliance", null);
        return Map.of("reviewId", reviewId, "deletedSnapshots", deleted);
    }

    public Map<String, Object> compareReviews(UUID baseReviewId, UUID otherReviewId, AuthenticatedUser user) {
        Review baseReview = requireAccess(baseReviewId, user);
        Review otherReview = requireAccess(otherReviewId, user);

        List<Finding> baseFindings = findingRepository.findByReviewIdOrderBySeverityAscStartLineAsc(baseReviewId);
        List<Finding> otherFindings = findingRepository.findByReviewIdOrderBySeverityAscStartLineAsc(otherReviewId);

        Map<String, Finding> baseByFp = new LinkedHashMap<>();
        for (Finding f : baseFindings) {
            if (f.getFingerprint() != null) {
                baseByFp.putIfAbsent(f.getFingerprint(), f);
            }
        }
        Map<String, Finding> otherByFp = new LinkedHashMap<>();
        for (Finding f : otherFindings) {
            if (f.getFingerprint() != null) {
                otherByFp.putIfAbsent(f.getFingerprint(), f);
            }
        }

        List<Finding> newFindings = new ArrayList<>();
        int unchangedCount = 0;
        for (Map.Entry<String, Finding> entry : otherByFp.entrySet()) {
            if (baseByFp.containsKey(entry.getKey())) {
                unchangedCount++;
            } else {
                newFindings.add(entry.getValue());
            }
        }

        List<Finding> resolvedFindings = new ArrayList<>();
        for (Map.Entry<String, Finding> entry : baseByFp.entrySet()) {
            if (!otherByFp.containsKey(entry.getKey())) {
                resolvedFindings.add(entry.getValue());
            }
        }

        int baseScore = baseReview.getQualityScore() == null ? 0 : baseReview.getQualityScore();
        int otherScore = otherReview.getQualityScore() == null ? 0 : otherReview.getQualityScore();
        int scoreDelta = otherScore - baseScore;

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("baseReviewId", baseReviewId);
        result.put("otherReviewId", otherReviewId);
        result.put("baseScore", baseReview.getQualityScore());
        result.put("otherScore", otherReview.getQualityScore());
        result.put("newFindings", newFindings);
        result.put("resolvedFindings", resolvedFindings);
        result.put("unchangedCount", unchangedCount);
        result.put("scoreDelta", scoreDelta);
        return result;
    }

    public Map<String, Object> getIntelligence(UUID reviewId, AuthenticatedUser user) {
        requireAccess(reviewId, user);
        List<DependencyRecord> deps = dependencyRepository.findByReviewId(reviewId);
        List<ProductionRiskScenario> risks = riskRepository.findByReviewIdOrderBySeverityAsc(reviewId);
        List<TestGapRecord> testGaps = testGapRepository.findByReviewId(reviewId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("dependencies", deps);
        result.put("circularCount", deps.stream().filter(DependencyRecord::isCircular).count());
        result.put("violationCount", deps.stream().filter(DependencyRecord::isViolation).count());
        result.put("riskScenarios", risks);
        result.put("productionRisks", risks);
        result.put("testGaps", testGaps);
        return result;
    }

    @Transactional
    public ReviewFeedback addFeedback(UUID reviewId, AuthenticatedUser user, FeedbackRequest req) {
        Review r = requireAccess(reviewId, user);
        ReviewFeedback fb = new ReviewFeedback();
        fb.setReviewId(reviewId);
        fb.setFindingId(req.findingId());
        fb.setUserId(user.id());
        fb.setAction(req.action() == null ? "COMMENT" : req.action().toUpperCase(Locale.ROOT));
        fb.setComment(req.comment());
        fb = feedbackRepository.save(fb);

        if (req.findingId() != null && req.action() != null) {
            findingRepository.findById(req.findingId()).ifPresent(f -> {
                if (!f.getReviewId().equals(reviewId)) return;
                switch (req.action().toUpperCase(Locale.ROOT)) {
                    case "ACCEPTED" -> f.setStatus(FindingStatus.ACCEPTED);
                    case "DISMISSED" -> f.setStatus(FindingStatus.DISMISSED);
                    case "FALSE_POSITIVE" -> {
                        f.setStatus(FindingStatus.DISMISSED);
                        f.setVerificationStatus(VerificationStatus.FALSE_POSITIVE);
                    }
                    case "RESOLVED" -> f.setStatus(FindingStatus.RESOLVED);
                    default -> {}
                }
                findingRepository.save(f);
            });
        }

        auditService.record(r.getOrganizationId(), user.id(), user.email(),
                "REVIEW_FEEDBACK", "REVIEW", reviewId.toString(),
                "Feedback action=" + fb.getAction(), null);
        return fb;
    }

    public byte[] exportPdfReport(UUID reviewId, AuthenticatedUser user) {
        Review r = requireAccess(reviewId, user);
        String repoName = repoRepository.findById(r.getRepositoryId()).map(RepoEntity::getName).orElse("unknown");
        return reportExportService.exportPdf(r, repoName,
                findingRepository.findByReviewIdOrderBySeverityAscStartLineAsc(reviewId),
                toolResultRepository.findByReviewId(reviewId));
    }

    public String exportSarifReport(UUID reviewId, AuthenticatedUser user) {
        Review r = requireAccess(reviewId, user);
        String repoName = repoRepository.findById(r.getRepositoryId()).map(RepoEntity::getName).orElse("unknown");
        List<SarifExporter.SarifFinding> sarifFindings = findingRepository
                .findByReviewIdOrderBySeverityAscStartLineAsc(reviewId).stream()
                .map(f -> new SarifExporter.SarifFinding(
                        f.getRuleId(),
                        f.getFingerprint(),
                        f.getTitle(),
                        f.getCategory() == null ? null : f.getCategory().name(),
                        f.getSeverity(),
                        f.getFilePath(),
                        f.getStartLine(),
                        f.getEndLine(),
                        f.getDescription(),
                        f.getCodeSnippet(),
                        f.getRemediation(),
                        f.getToolSource(),
                        f.getVerificationStatus() == null ? null : f.getVerificationStatus().name(),
                        f.getConfidence(),
                        f.getCweId(),
                        f.getOwaspCategory(),
                        f.getStatus() == null ? null : f.getStatus().name(),
                        f.isAiGenerated()
                ))
                .toList();
        return sarifExporter.export(reviewId, repoName, sarifFindings);
    }

    public Map<String, Object> exportJsonReport(UUID reviewId, AuthenticatedUser user) {
        Review r = requireAccess(reviewId, user);
        String repoName = repoRepository.findById(r.getRepositoryId()).map(RepoEntity::getName).orElse("unknown");
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("review", r);
        report.put("repositoryName", repoName);
        report.put("toolResults", toolResultRepository.findByReviewId(reviewId));
        report.put("findings", findingRepository.findByReviewIdOrderBySeverityAscStartLineAsc(reviewId));
        report.put("intelligence", getIntelligence(reviewId, user));
        return report;
    }
}
