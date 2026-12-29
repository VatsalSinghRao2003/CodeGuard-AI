package com.codeguard.review;

import com.codeguard.common.Enums.FindingCategory;
import com.codeguard.common.Enums.Severity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface FindingRepository extends JpaRepository<Finding, UUID> {
    List<Finding> findByReviewIdOrderBySeverityAscStartLineAsc(UUID reviewId);
    List<Finding> findByOrganizationIdInAndCategoryInOrderByCreatedAtDesc(List<UUID> orgIds, List<FindingCategory> categories);
    long countByOrganizationIdInAndSeverity(List<UUID> orgIds, Severity severity);
    void deleteByReviewId(UUID reviewId);
}
