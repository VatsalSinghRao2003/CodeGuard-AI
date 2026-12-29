package com.codeguard.pullrequest;

import com.codeguard.audit.AuditService;
import com.codeguard.auth.AuthenticatedUser;
import com.codeguard.common.ApiException;
import com.codeguard.common.Enums.Role;
import com.codeguard.organization.OrganizationService;
import com.codeguard.repository.RepoEntity;
import com.codeguard.repository.RepoService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class PullRequestService {
    private static final Set<Role> WRITE_ROLES = Set.of(Role.ORGANIZATION_ADMIN, Role.DEVELOPER, Role.REVIEWER);

    private final PullRequestRepository pullRequestRepository;
    private final ChangedFileRepository changedFileRepository;
    private final RepoService repoService;
    private final OrganizationService orgService;
    private final AuditService auditService;

    public PullRequestService(PullRequestRepository pullRequestRepository,
                              ChangedFileRepository changedFileRepository,
                              RepoService repoService,
                              OrganizationService orgService,
                              AuditService auditService) {
        this.pullRequestRepository = pullRequestRepository;
        this.changedFileRepository = changedFileRepository;
        this.repoService = repoService;
        this.orgService = orgService;
        this.auditService = auditService;
    }

    public record ChangedFileDto(
            String filePath,
            String changeType,
            int linesAdded,
            int linesDeleted,
            String patchContent,
            String language
    ) {}

    public record CreatePullRequestCommand(
            int prNumber,
            String title,
            String description,
            String author,
            String sourceBranch,
            String targetBranch,
            String headCommitSha,
            String baseCommitSha,
            String state,
            String externalUrl,
            List<ChangedFileDto> changedFiles
    ) {}

    public record PullRequestDetail(
            PullRequest pullRequest,
            List<ChangedFile> changedFiles
    ) {}

    public List<PullRequest> listByRepository(UUID repoId, AuthenticatedUser user) {
        repoService.requireAccess(repoId, user);
        return pullRequestRepository.findByRepositoryIdOrderByCreatedAtDesc(repoId);
    }

    public PullRequestDetail getDetail(UUID prId, AuthenticatedUser user) {
        PullRequest pr = pullRequestRepository.findById(prId)
                .orElseThrow(() -> ApiException.notFound("Pull request not found"));
        repoService.requireAccess(pr.getRepositoryId(), user);
        List<ChangedFile> files = changedFileRepository.findByPullRequestId(prId);
        return new PullRequestDetail(pr, files);
    }

    @Transactional
    public PullRequestDetail create(UUID repoId, AuthenticatedUser user, CreatePullRequestCommand cmd) {
        RepoEntity repo = repoService.requireAccess(repoId, user);
        orgService.requireRole(repo.getOrganizationId(), user, WRITE_ROLES);

        if (pullRequestRepository.findByRepositoryIdAndPrNumber(repoId, cmd.prNumber()).isPresent()) {
            throw ApiException.conflict("Pull request #" + cmd.prNumber() + " already exists for this repository");
        }

        List<ChangedFileDto> fileDtos = cmd.changedFiles() != null ? cmd.changedFiles() : List.of();
        int totalAdded = fileDtos.stream().mapToInt(f -> Math.max(0, f.linesAdded())).sum();
        int totalDeleted = fileDtos.stream().mapToInt(f -> Math.max(0, f.linesDeleted())).sum();

        PullRequest pr = new PullRequest();
        pr.setRepositoryId(repoId);
        pr.setPrNumber(cmd.prNumber());
        pr.setTitle(cmd.title().trim());
        pr.setDescription(cmd.description());
        pr.setAuthor(cmd.author() != null && !cmd.author().isBlank() ? cmd.author().trim() : user.fullName());
        pr.setSourceBranch(cmd.sourceBranch().trim());
        pr.setTargetBranch(cmd.targetBranch().trim());
        pr.setHeadCommitSha(cmd.headCommitSha());
        pr.setBaseCommitSha(cmd.baseCommitSha());
        pr.setState(cmd.state() != null && !cmd.state().isBlank() ? cmd.state().trim().toUpperCase() : "OPEN");
        pr.setExternalUrl(cmd.externalUrl());
        pr.setFilesChanged(fileDtos.size());
        pr.setLinesAdded(totalAdded);
        pr.setLinesDeleted(totalDeleted);
        pr = pullRequestRepository.save(pr);

        UUID prId = pr.getId();
        List<ChangedFile> savedFiles = fileDtos.stream().map(dto -> {
            ChangedFile cf = new ChangedFile();
            cf.setPullRequestId(prId);
            cf.setFilePath(dto.filePath().trim());
            cf.setChangeType(dto.changeType() != null && !dto.changeType().isBlank() ? dto.changeType().trim().toUpperCase() : "MODIFIED");
            cf.setLinesAdded(Math.max(0, dto.linesAdded()));
            cf.setLinesDeleted(Math.max(0, dto.linesDeleted()));
            cf.setPatchContent(dto.patchContent());
            cf.setLanguage(dto.language());
            return changedFileRepository.save(cf);
        }).toList();

        auditService.record(repo.getOrganizationId(), user.id(), user.email(),
                "PR_CREATED", "PULL_REQUEST", pr.getId().toString(),
                "Registered PR #" + pr.getPrNumber() + " in " + repo.getFullName(), null);
        return new PullRequestDetail(pr, savedFiles);
    }
}
