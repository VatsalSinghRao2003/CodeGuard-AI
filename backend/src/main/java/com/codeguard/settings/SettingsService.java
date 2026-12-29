package com.codeguard.settings;

import com.codeguard.audit.AuditService;
import com.codeguard.auth.AuthenticatedUser;
import com.codeguard.common.CodeGuardProperties;
import com.codeguard.common.Enums.Role;
import com.codeguard.organization.OrganizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Service
public class SettingsService {
    private final WorkspaceSettingsRepository repository;
    private final OrganizationService orgService;
    private final CodeGuardProperties properties;
    private final AuditService auditService;

    public SettingsService(WorkspaceSettingsRepository repository,
                           OrganizationService orgService,
                           CodeGuardProperties properties,
                           AuditService auditService) {
        this.repository = repository;
        this.orgService = orgService;
        this.properties = properties;
        this.auditService = auditService;
    }

    public record AiStatusDto(
            String configuredProvider,
            String defaultModel,
            boolean localOnly,
            boolean openAiKeyPresent
    ) {}

    public record GithubStatusDto(
            boolean configured,
            String status
    ) {}

    public record SettingsResponse(
            UUID id,
            UUID organizationId,
            String aiProvider,
            String aiModel,
            boolean aiLocalOnly,
            boolean notifyOnCritical,
            boolean notifyOnReviewDone,
            boolean autoScanPr,
            int maxFilesPerScan,
            String excludedPaths,
            Instant updatedAt,
            AiStatusDto aiStatus,
            GithubStatusDto githubStatus
    ) {}

    public record UpdateSettingsRequest(
            String aiProvider,
            String aiModel,
            boolean aiLocalOnly,
            boolean notifyOnCritical,
            boolean notifyOnReviewDone,
            boolean autoScanPr,
            int maxFilesPerScan,
            String excludedPaths
    ) {}

    @Transactional
    public WorkspaceSettings createDefaultSettings(UUID organizationId) {
        return repository.findByOrganizationId(organizationId).orElseGet(() -> {
            WorkspaceSettings settings = new WorkspaceSettings();
            settings.setOrganizationId(organizationId);
            settings.setAiProvider(properties.getAi().getProvider());
            settings.setAiModel(resolveDefaultModel(properties.getAi().getProvider()));
            settings.setAiLocalOnly(properties.getAi().isLocalOnly());
            settings.setNotifyOnCritical(true);
            settings.setNotifyOnReviewDone(true);
            settings.setAutoScanPr(false);
            settings.setMaxFilesPerScan(properties.getAnalysis().getMaxFiles());
            settings.setExcludedPaths("node_modules,dist,target,build,.git,coverage");
            return repository.save(settings);
        });
    }

    @Transactional
    public SettingsResponse getSettings(UUID organizationId, AuthenticatedUser user) {
        orgService.requireMembership(organizationId, user);
        WorkspaceSettings settings = createDefaultSettings(organizationId);
        return toResponse(settings);
    }

    @Transactional
    public SettingsResponse updateSettings(UUID organizationId, AuthenticatedUser user, UpdateSettingsRequest req) {
        orgService.requireRole(organizationId, user, Set.of(Role.ORGANIZATION_ADMIN));
        WorkspaceSettings settings = createDefaultSettings(organizationId);
        if (req.aiProvider() != null && !req.aiProvider().isBlank()) {
            settings.setAiProvider(req.aiProvider().trim().toLowerCase());
        }
        settings.setAiModel(req.aiModel() != null ? req.aiModel().trim() : null);
        settings.setAiLocalOnly(req.aiLocalOnly());
        settings.setNotifyOnCritical(req.notifyOnCritical());
        settings.setNotifyOnReviewDone(req.notifyOnReviewDone());
        settings.setAutoScanPr(req.autoScanPr());
        settings.setMaxFilesPerScan(Math.max(10, Math.min(req.maxFilesPerScan(), 5000)));
        if (req.excludedPaths() != null) {
            settings.setExcludedPaths(req.excludedPaths().trim());
        }
        settings = repository.save(settings);

        auditService.record(organizationId, user.id(), user.email(),
                "SETTINGS_UPDATED", "WORKSPACE_SETTINGS", settings.getId().toString(),
                "Updated workspace settings (aiProvider=" + settings.getAiProvider() + ")", null);
        return toResponse(settings);
    }

    private SettingsResponse toResponse(WorkspaceSettings s) {
        String provider = properties.getAi().getProvider();
        boolean openAiKeyPresent = properties.getAi().getOpenai().getApiKey() != null
                && !properties.getAi().getOpenai().getApiKey().isBlank();
        boolean githubConfigured = properties.getGithub().isConfigured();

        return new SettingsResponse(
                s.getId(),
                s.getOrganizationId(),
                s.getAiProvider(),
                s.getAiModel(),
                s.isAiLocalOnly(),
                s.isNotifyOnCritical(),
                s.isNotifyOnReviewDone(),
                s.isAutoScanPr(),
                s.getMaxFilesPerScan(),
                s.getExcludedPaths(),
                s.getUpdatedAt(),
                new AiStatusDto(
                        provider,
                        resolveDefaultModel(provider),
                        properties.getAi().isLocalOnly(),
                        openAiKeyPresent
                ),
                new GithubStatusDto(
                        githubConfigured,
                        githubConfigured ? "READY" : "CONFIGURATION_REQUIRED"
                )
        );
    }

    private String resolveDefaultModel(String provider) {
        if ("ollama".equalsIgnoreCase(provider)) {
            return properties.getAi().getOllama().getModel();
        }
        if ("openai".equalsIgnoreCase(provider)) {
            return properties.getAi().getOpenai().getModel();
        }
        return null;
    }
}
