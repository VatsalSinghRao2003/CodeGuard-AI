package com.codeguard.github;

import com.codeguard.auth.AuthenticatedUser;
import com.codeguard.github.GithubService.CheckSummaryRequest;
import com.codeguard.github.GithubService.CheckSummaryResponse;
import com.codeguard.github.GithubService.GithubConnectResponse;
import com.codeguard.github.GithubService.GithubStatusResponse;
import com.codeguard.github.GithubService.WebhookProcessResponse;
import com.codeguard.organization.OrganizationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class GithubController {
    private final GithubService githubService;
    private final OrganizationService orgService;

    public GithubController(GithubService githubService, OrganizationService orgService) {
        this.githubService = githubService;
        this.orgService = orgService;
    }

    public record CallbackPayload(String code, String installationId, String accountLogin, String state) {}

    @GetMapping("/integrations/github/status")
    public GithubStatusResponse status(@AuthenticationPrincipal AuthenticatedUser user,
                                       @RequestParam(required = false) UUID organizationId) {
        UUID orgId = organizationId != null ? organizationId : orgService.resolveDefaultOrganizationId(user);
        return githubService.getStatus(orgId, user);
    }

    @RequestMapping(value = "/integrations/github/connect", method = {RequestMethod.GET, RequestMethod.POST})
    public GithubConnectResponse connect(@AuthenticationPrincipal AuthenticatedUser user,
                                         @RequestParam(required = false) UUID organizationId) {
        UUID orgId = organizationId != null ? organizationId : orgService.resolveDefaultOrganizationId(user);
        return githubService.initiateConnect(orgId, user);
    }

    @PostMapping("/integrations/github/callback")
    public GithubStatusResponse callback(@AuthenticationPrincipal AuthenticatedUser user,
                                         @RequestParam(required = false) UUID organizationId,
                                         @RequestParam(required = false) String state,
                                         @RequestBody(required = false) CallbackPayload payload) {
        UUID orgId = organizationId != null ? organizationId : orgService.resolveDefaultOrganizationId(user);
        CallbackPayload body = payload != null ? payload : new CallbackPayload(null, null, null, null);
        String effectiveState = (body.state() != null && !body.state().isBlank()) ? body.state() : state;
        return githubService.handleCallback(orgId, user, body.code(), body.installationId(), body.accountLogin(), effectiveState);
    }

    @PostMapping("/integrations/github/check-summary")
    public CheckSummaryResponse checkSummary(@AuthenticationPrincipal AuthenticatedUser user,
                                             @RequestBody(required = false) CheckSummaryRequest request) {
        return githubService.formatCheckSummary(request);
    }

    @PostMapping("/webhooks/github")
    public WebhookProcessResponse webhook(
            @RequestHeader(value = "X-GitHub-Delivery", required = false) String deliveryId,
            @RequestHeader(value = "X-GitHub-Event", required = false) String eventType,
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature,
            @RequestBody(required = false) String rawPayload) {
        return githubService.processWebhook(deliveryId, eventType, signature, rawPayload);
    }
}
