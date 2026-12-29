package com.codeguard.architecture;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DependencyRecordRepository extends JpaRepository<DependencyRecord, UUID> {
    List<DependencyRecord> findByReviewId(UUID reviewId);
    List<DependencyRecord> findByRepositoryId(UUID repositoryId);
    List<DependencyRecord> findByRepositoryIdIn(List<UUID> repositoryIds);
    List<DependencyRecord> findByReviewIdAndIsCircularTrue(UUID reviewId);
    List<DependencyRecord> findByReviewIdAndIsViolationTrue(UUID reviewId);
    void deleteByRepositoryId(UUID repositoryId);
}
