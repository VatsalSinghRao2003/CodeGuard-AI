package com.codeguard.indexing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RepositoryChunkRepository extends JpaRepository<RepositoryChunk, UUID> {
    List<RepositoryChunk> findByRepositoryId(UUID repositoryId);
    List<RepositoryChunk> findByOrganizationIdAndRepositoryId(UUID organizationId, UUID repositoryId);
    List<RepositoryChunk> findByRepositoryIdAndFilePath(UUID repositoryId, String filePath);
    void deleteByRepositoryId(UUID repositoryId);
    long countByRepositoryId(UUID repositoryId);
}
