package com.codeguard.review;

import com.codeguard.common.Enums.ReviewStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Periodically recovers abandoned in-progress review jobs whose worker lease has expired
 * (e.g., due to process crash or unexpected shutdown).
 */
@Service
public class ReviewJobRecoveryService {
    private static final Logger log = LoggerFactory.getLogger(ReviewJobRecoveryService.class);
    static final Duration STALE_LEASE_THRESHOLD = Duration.ofMinutes(10);

    private static final Set<ReviewStatus> IN_PROGRESS_STATUSES = Set.of(
            ReviewStatus.VALIDATING,
            ReviewStatus.FETCHING,
            ReviewStatus.INDEXING,
            ReviewStatus.ANALYZING,
            ReviewStatus.AI_REVIEW,
            ReviewStatus.AGGREGATING
    );

    private final ReviewJobRepository jobRepository;
    private final ReviewRepository reviewRepository;

    public ReviewJobRecoveryService(ReviewJobRepository jobRepository,
                                    ReviewRepository reviewRepository) {
        this.jobRepository = jobRepository;
        this.reviewRepository = reviewRepository;
    }

    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public int recoverStaleJobs() {
        Instant now = Instant.now();
        Instant cutoff = now.minus(STALE_LEASE_THRESHOLD);
        List<ReviewJob> staleJobs = jobRepository.findByStatusInAndLockedAtBefore(IN_PROGRESS_STATUSES, cutoff);
        if (staleJobs.isEmpty()) {
            return 0;
        }

        String recoveryMessage = "Review job lease expired after " + STALE_LEASE_THRESHOLD.toMinutes()
                + " minutes without heartbeat (recovered as FAILED after worker crash or timeout).";

        int recovered = 0;
        for (ReviewJob job : staleJobs) {
            Instant previousLock = job.getLockedAt();
            job.setStatus(ReviewStatus.FAILED);
            job.setLockedAt(null);
            job.setLastError(recoveryMessage);
            jobRepository.save(job);

            reviewRepository.findById(job.getReviewId()).ifPresent(review -> {
                if (IN_PROGRESS_STATUSES.contains(review.getStatus()) || review.getStatus() == ReviewStatus.QUEUED) {
                    review.setStatus(ReviewStatus.FAILED);
                    review.setCurrentStage("FAILED");
                    review.setErrorMessage(recoveryMessage);
                    review.setCompletedAt(now);
                    if (review.getStartedAt() != null) {
                        review.setDurationMs(Duration.between(review.getStartedAt(), now).toMillis());
                    }
                    reviewRepository.save(review);
                }
            });
            recovered++;
            log.warn("Recovered stale review job id={} reviewId={} lockedAt={}",
                    job.getId(), job.getReviewId(), previousLock);
        }
        return recovered;
    }
}
