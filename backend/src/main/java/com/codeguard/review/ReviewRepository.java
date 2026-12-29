package com.codeguard.review;

import com.codeguard.common.Enums.ReviewStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface ReviewRepository extends JpaRepository<Review, UUID> {
    Page<Review> findByOrganizationIdInOrderByCreatedAtDesc(List<UUID> orgIds, Pageable pageable);
    Page<Review> findByOrganizationIdInAndStatusOrderByCreatedAtDesc(List<UUID> orgIds, ReviewStatus status, Pageable pageable);
    List<Review> findTop20ByOrganizationIdInOrderByCreatedAtDesc(List<UUID> orgIds);
    List<Review> findByRepositoryIdOrderByCreatedAtDesc(UUID repositoryId);
    long countByOrganizationIdIn(List<UUID> orgIds);
}
