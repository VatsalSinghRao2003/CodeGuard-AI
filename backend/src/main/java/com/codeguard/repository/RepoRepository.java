package com.codeguard.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RepoRepository extends JpaRepository<RepoEntity, UUID> {
    List<RepoEntity> findByOrganizationIdOrderByUpdatedAtDesc(UUID organizationId);
    List<RepoEntity> findByOrganizationIdInOrderByUpdatedAtDesc(List<UUID> organizationIds);
    Optional<RepoEntity> findByOrganizationIdAndFullName(UUID organizationId, String fullName);
    boolean existsByOrganizationIdAndFullName(UUID organizationId, String fullName);
}
