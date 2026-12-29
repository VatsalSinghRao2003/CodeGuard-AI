package com.codeguard.review;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface TechnicalDebtRecordRepository extends JpaRepository<TechnicalDebtRecord, UUID> {
    List<TechnicalDebtRecord> findByOrganizationIdInOrderByRecordedAtDesc(List<UUID> orgIds);
    void deleteByReviewId(UUID reviewId);
}
