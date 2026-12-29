package com.codeguard.review;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface ReviewFileSnapshotRepository extends JpaRepository<ReviewFileSnapshot, UUID> {
    List<ReviewFileSnapshot> findByReviewIdOrderByFilePathAsc(UUID reviewId);
    long deleteByReviewId(UUID reviewId);
}
