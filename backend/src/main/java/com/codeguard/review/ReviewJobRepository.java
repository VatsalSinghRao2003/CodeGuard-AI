package com.codeguard.review;

import com.codeguard.common.Enums.ReviewStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReviewJobRepository extends JpaRepository<ReviewJob, UUID> {
    Optional<ReviewJob> findByReviewId(UUID reviewId);
    List<ReviewJob> findByStatusInAndLockedAtBefore(Collection<ReviewStatus> statuses, Instant cutoff);
}
