package com.codeguard.repository;

import com.codeguard.audit.AuditService;
import com.codeguard.auth.AuthenticatedUser;
import com.codeguard.common.ApiException;
import com.codeguard.common.Enums.Role;
import com.codeguard.organization.OrganizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class RepoService {
    private static final Set<Role> WRITE_ROLES = Set.of(Role.ORGANIZATION_ADMIN, Role.DEVELOPER);
    private static final Set<Role> ADMIN_ROLES = Set.of(Role.ORGANIZATION_ADMIN);

    private final RepoRepository repoRepository;
    private final OrganizationService orgService;
    private final AuditService auditService;

    public RepoService(RepoRepository repoRepository,
                       OrganizationService orgService,
                       AuditService auditService) {
        this.repoRepository = repoRepository;
        this.orgService = orgService;
        this.auditService = auditService;
    }

    public record CreateRepoRequest(
            UUID organizationId,
            String name,
            String fullName,
            String provider,
            String cloneUrl,
            String defaultBranch,
            String primaryLanguage,
            String description,
            String visibility
    ) {}

    public record UpdateRepoRequest(
            String name,
            String defaultBranch,
            String primaryLanguage,
            String description,
            String visibility,
            String status
    ) {}

    public List<RepoEntity> listForUser(AuthenticatedUser user, UUID organizationId) {
        if (organizationId != null) {
            orgService.requireMembership(organizationId, user);
            return repoRepository.findByOrganizationIdOrderByUpdatedAtDesc(organizationId);
        }
        List<UUID> orgIds = orgService.getUserOrganizationIds(user.id());
        if (orgIds.isEmpty()) return List.of();
        return repoRepository.findByOrganizationIdInOrderByUpdatedAtDesc(orgIds);
    }

    /**
     * Verifies that the authenticated user belongs to the repository's organization and returns the entity.
     */
    public RepoEntity requireAccess(UUID repoId, AuthenticatedUser user) {
        RepoEntity repo = repoRepository.findById(repoId)
                .orElseThrow(() -> ApiException.notFound("Repository not found"));
        orgService.requireMembership(repo.getOrganizationId(), user);
        return repo;
    }

    @Transactional
    public RepoEntity create(AuthenticatedUser user, CreateRepoRequest req) {
        UUID orgId = req.organizationId() != null
                ? req.organizationId()
                : orgService.resolveDefaultOrganizationId(user);
        orgService.requireRole(orgId, user, WRITE_ROLES);

        String cleanName = req.name().trim();
        String fullName = (req.fullName() != null && !req.fullName().isBlank())
                ? req.fullName().trim()
                : cleanName;

        if (repoRepository.existsByOrganizationIdAndFullName(orgId, fullName)) {
            throw ApiException.conflict("Repository already exists: " + fullName);
        }

        RepoEntity repo = new RepoEntity();
        repo.setOrganizationId(orgId);
        repo.setName(cleanName);
        repo.setFullName(fullName);
        repo.setProvider(req.provider() != null && !req.provider().isBlank() ? req.provider().trim().toUpperCase() : "ZIP_UPLOAD");
        repo.setCloneUrl(req.cloneUrl());
        repo.setDefaultBranch(req.defaultBranch() != null && !req.defaultBranch().isBlank() ? req.defaultBranch().trim() : "main");
        repo.setPrimaryLanguage(req.primaryLanguage());
        repo.setDescription(req.description());
        repo.setVisibility(req.visibility() != null && !req.visibility().isBlank() ? req.visibility().trim().toUpperCase() : "PRIVATE");
        repo.setStatus("ACTIVE");
        repo.setCreatedBy(user.id());
        repo = repoRepository.save(repo);

        auditService.record(orgId, user.id(), user.email(),
                "REPOSITORY_CREATED", "REPOSITORY", repo.getId().toString(),
                "Created repository: " + repo.getFullName(), null);
        return repo;
    }

    @Transactional
    public RepoEntity update(UUID repoId, AuthenticatedUser user, UpdateRepoRequest req) {
        RepoEntity repo = requireAccess(repoId, user);
        orgService.requireRole(repo.getOrganizationId(), user, WRITE_ROLES);

        if (req.name() != null && !req.name().isBlank()) repo.setName(req.name().trim());
        if (req.defaultBranch() != null && !req.defaultBranch().isBlank()) repo.setDefaultBranch(req.defaultBranch().trim());
        if (req.primaryLanguage() != null) repo.setPrimaryLanguage(req.primaryLanguage().trim());
        if (req.description() != null) repo.setDescription(req.description().trim());
        if (req.visibility() != null && !req.visibility().isBlank()) repo.setVisibility(req.visibility().trim().toUpperCase());
        if (req.status() != null && !req.status().isBlank()) repo.setStatus(req.status().trim().toUpperCase());

        repo = repoRepository.save(repo);
        auditService.record(repo.getOrganizationId(), user.id(), user.email(),
                "REPOSITORY_UPDATED", "REPOSITORY", repo.getId().toString(),
                "Updated repository: " + repo.getFullName(), null);
        return repo;
    }

    @Transactional
    public void delete(UUID repoId, AuthenticatedUser user) {
        RepoEntity repo = requireAccess(repoId, user);
        orgService.requireRole(repo.getOrganizationId(), user, ADMIN_ROLES);
        repoRepository.delete(repo);
        auditService.record(repo.getOrganizationId(), user.id(), user.email(),
                "REPOSITORY_DELETED", "REPOSITORY", repo.getId().toString(),
                "Deleted repository: " + repo.getFullName(), null);
    }

    @Transactional
    public void markScanned(UUID repoId, String primaryLanguage, String languagesJson) {
        repoRepository.findById(repoId).ifPresent(repo -> {
            repo.setLastScannedAt(Instant.now());
            if (primaryLanguage != null && !primaryLanguage.isBlank()) {
                repo.setPrimaryLanguage(primaryLanguage);
            }
            if (languagesJson != null && !languagesJson.isBlank()) {
                repo.setLanguagesJson(languagesJson);
            }
            repoRepository.save(repo);
        });
    }
}
