package com.codeguard.settings;

import com.codeguard.auth.AuthenticatedUser;
import com.codeguard.organization.OrganizationService;
import com.codeguard.settings.SettingsService.SettingsResponse;
import com.codeguard.settings.SettingsService.UpdateSettingsRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/settings")
public class SettingsController {
    private final SettingsService settingsService;
    private final OrganizationService orgService;

    public SettingsController(SettingsService settingsService, OrganizationService orgService) {
        this.settingsService = settingsService;
        this.orgService = orgService;
    }

    public record UpdateSettingsPayload(
            @Size(max = 40) String aiProvider,
            @Size(max = 120) String aiModel,
            boolean aiLocalOnly,
            boolean notifyOnCritical,
            boolean notifyOnReviewDone,
            boolean autoScanPr,
            @Min(10) @Max(5000) int maxFilesPerScan,
            @Size(max = 1000) String excludedPaths
    ) {}

    @GetMapping
    public SettingsResponse get(@AuthenticationPrincipal AuthenticatedUser user,
                                @RequestParam(required = false) UUID organizationId) {
        UUID orgId = organizationId != null ? organizationId : orgService.resolveDefaultOrganizationId(user);
        return settingsService.getSettings(orgId, user);
    }

    @PutMapping
    public SettingsResponse update(@AuthenticationPrincipal AuthenticatedUser user,
                                   @RequestParam(required = false) UUID organizationId,
                                   @Valid @RequestBody UpdateSettingsPayload req) {
        UUID orgId = organizationId != null ? organizationId : orgService.resolveDefaultOrganizationId(user);
        return settingsService.updateSettings(orgId, user, new UpdateSettingsRequest(
                req.aiProvider(),
                req.aiModel(),
                req.aiLocalOnly(),
                req.notifyOnCritical(),
                req.notifyOnReviewDone(),
                req.autoScanPr(),
                req.maxFilesPerScan(),
                req.excludedPaths()
        ));
    }
}
