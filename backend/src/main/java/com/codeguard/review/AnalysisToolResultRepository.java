package com.codeguard.review;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface AnalysisToolResultRepository extends JpaRepository<AnalysisToolResult, UUID> {
    List<AnalysisToolResult> findByReviewId(UUID reviewId);
    void deleteByReviewId(UUID reviewId);
}
