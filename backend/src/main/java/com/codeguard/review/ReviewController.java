package com.codeguard.review;

import com.codeguard.auth.AuthenticatedUser;
import com.codeguard.common.ApiResponse;
import com.codeguard.common.Enums.FindingCategory;
import com.codeguard.common.Enums.ReviewStatus;
import com.codeguard.common.Enums.Severity;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class ReviewController {
    private final ReviewService reviewService;
    private final ReviewJobRepository jobRepository;

    public ReviewController(ReviewService reviewService, ReviewJobRepository jobRepository) {
        this.reviewService = reviewService;
        this.jobRepository = jobRepository;
    }

    @GetMapping("/reviews")
    public ApiResponse.PageResult<Map<String, Object>> list(@AuthenticationPrincipal AuthenticatedUser user,
                                                            @RequestParam(defaultValue = "0") int page,
                                                            @RequestParam(defaultValue = "20") int size,
                                                            @RequestParam(required = false) UUID organizationId,
                                                            @RequestParam(required = false) ReviewStatus status) {
        return reviewService.listReviews(user, page, size, organizationId, status);
    }

    @GetMapping("/repositories/{repoId}/reviews")
    public List<Map<String, Object>> listByRepository(@AuthenticationPrincipal AuthenticatedUser user,
                                                      @PathVariable UUID repoId) {
        return reviewService.listReviewsForRepository(repoId, user);
    }

    @PostMapping("/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public Review submitSnippet(@AuthenticationPrincipal AuthenticatedUser user,
                                @Valid @RequestBody ReviewService.CreateReviewRequest req) {
        return reviewService.submitSnippetReview(user, req);
    }

    @PostMapping("/reviews/async")
    public ResponseEntity<Review> submitSnippetAsync(@AuthenticationPrincipal AuthenticatedUser user,
                                                     @Valid @RequestBody ReviewService.CreateReviewRequest req) {
        Review queued = reviewService.submitAsyncSnippetReview(user, req);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(queued);
    }

    @PostMapping("/reviews/{id}/cancel")
    public Review cancelReview(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return reviewService.cancelReview(id, user);
    }

    @GetMapping("/jobs/{reviewId}")
    public Map<String, Object> jobStatus(@AuthenticationPrincipal AuthenticatedUser user,
                                         @PathVariable UUID reviewId) {
        return reviewService.getJobStatus(reviewId, user);
    }

    @PostMapping(value = "/uploads/repository", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Review uploadZip(@AuthenticationPrincipal AuthenticatedUser user,
                            @RequestParam("file") MultipartFile file,
                            @RequestParam(required = false) UUID organizationId,
                            @RequestParam(required = false) String repositoryName) {
        return reviewService.submitZipReview(user, organizationId, repositoryName, file);
    }

    @GetMapping("/uploads/{reviewId}/status")
    public Map<String, Object> uploadStatus(@AuthenticationPrincipal AuthenticatedUser user,
                                            @PathVariable UUID reviewId) {
        Review r = reviewService.requireAccess(reviewId, user);
        var job = jobRepository.findByReviewId(reviewId).orElse(null);
        return Map.of(
                "reviewId", r.getId(),
                "status", r.getStatus(),
                "progressPercent", r.getProgressPercent(),
                "currentStage", r.getCurrentStage() == null ? "" : r.getCurrentStage(),
                "jobStatus", job == null ? r.getStatus() : job.getStatus()
        );
    }

    @PostMapping("/repositories/{repoId}/scan")
    @ResponseStatus(HttpStatus.CREATED)
    public Review scanRepository(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID repoId) {
        return reviewService.triggerRepositoryScan(repoId, user);
    }

    @PostMapping("/pull-requests/{id}/review")
    @ResponseStatus(HttpStatus.CREATED)
    public Review reviewPullRequest(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return reviewService.triggerPullRequestReview(id, user);
    }

    @GetMapping("/reviews/{id}")
    public Map<String, Object> detail(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return reviewService.getDetail(id, user);
    }

    @GetMapping("/reviews/{id}/findings")
    public List<Finding> findings(@AuthenticationPrincipal AuthenticatedUser user,
                                  @PathVariable UUID id,
                                  @RequestParam(required = false) Severity severity,
                                  @RequestParam(required = false) FindingCategory category,
                                  @RequestParam(required = false) String search) {
        return reviewService.getFindings(id, user, severity, category, search);
    }

    @GetMapping("/reviews/{id}/files")
    public List<ReviewFileSnapshot> files(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return reviewService.getFileSnapshots(id, user);
    }

    @DeleteMapping("/reviews/{id}/snapshots")
    public Map<String, Object> deleteSnapshots(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return reviewService.deleteFileSnapshots(id, user);
    }

    @GetMapping("/reviews/{id}/compare/{otherReviewId}")
    public Map<String, Object> compare(@AuthenticationPrincipal AuthenticatedUser user,
                                       @PathVariable UUID id,
                                       @PathVariable UUID otherReviewId) {
        return reviewService.compareReviews(id, otherReviewId, user);
    }

    @GetMapping("/reviews/{id}/intelligence")
    public Map<String, Object> intelligence(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return reviewService.getIntelligence(id, user);
    }

    @PostMapping("/reviews/{id}/feedback")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewFeedback feedback(@AuthenticationPrincipal AuthenticatedUser user,
                                   @PathVariable UUID id,
                                   @Valid @RequestBody ReviewService.FeedbackRequest req) {
        return reviewService.addFeedback(id, user, req);
    }

    @PostMapping("/reviews/{id}/recheck")
    @ResponseStatus(HttpStatus.CREATED)
    public Review recheck(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return reviewService.recheckReview(id, user);
    }

    @GetMapping("/reviews/{id}/report")
    public ResponseEntity<?> report(@AuthenticationPrincipal AuthenticatedUser user,
                                    @PathVariable UUID id,
                                    @RequestParam(defaultValue = "json") String format) {
        if ("pdf".equalsIgnoreCase(format)) {
            byte[] pdf = reviewService.exportPdfReport(id, user);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=codeguard-review-" + id + ".pdf")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(pdf);
        }
        if ("sarif".equalsIgnoreCase(format)) {
            String sarif = reviewService.exportSarifReport(id, user);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=codeguard-review-" + id + ".sarif")
                    .contentType(MediaType.parseMediaType("application/sarif+json"))
                    .body(sarif);
        }
        return ResponseEntity.ok(reviewService.exportJsonReport(id, user));
    }
}
