package com.codeguard.review;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface ReviewFeedbackRepository extends JpaRepository<ReviewFeedback, UUID> {
    List<ReviewFeedback> findByReviewIdOrderByCreatedAtDesc(UUID reviewId);
}
