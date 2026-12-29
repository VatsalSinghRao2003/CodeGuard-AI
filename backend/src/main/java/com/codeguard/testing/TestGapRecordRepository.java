package com.codeguard.testing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TestGapRecordRepository extends JpaRepository<TestGapRecord, UUID> {
    List<TestGapRecord> findByReviewId(UUID reviewId);
    List<TestGapRecord> findByReviewIdIn(List<UUID> reviewIds);
    void deleteByReviewId(UUID reviewId);
}
