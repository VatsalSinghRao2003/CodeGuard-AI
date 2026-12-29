package com.codeguard.pullrequest;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface ChangedFileRepository extends JpaRepository<ChangedFile, UUID> {
    List<ChangedFile> findByPullRequestId(UUID pullRequestId);
}
