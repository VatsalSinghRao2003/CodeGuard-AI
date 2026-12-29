package com.codeguard.github;

import com.codeguard.audit.AuditService;
import com.codeguard.auth.AuthenticatedUser;
import com.codeguard.common.ApiException;
import com.codeguard.common.CodeGuardProperties;
import com.codeguard.common.Enums.Role;
import com.codeguard.common.HashUtils;
import com.codeguard.organization.OrganizationService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class GithubService {
    private static final Logger log = LoggerFactory.getLogger(GithubService.class);
    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final Duration OAUTH_STATE_TTL = Duration.ofMinutes(10);

    private final GithubInstallationRepository installationRepository;
    private final WebhookEventRepository webhookEventRepository;
    private final OrganizationService orgService;
    private final CodeGuardProperties properties;
    private final AuditService auditService;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ConcurrentHashMap<String, OAuthStateEntry> oauthStates = new ConcurrentHashMap<>();

    public record OAuthStateEntry(UUID organizationId, UUID userId, Instant expiresAt) {}

    public GithubService(GithubInstallationRepository installationRepository,
                         WebhookEventRepository webhookEventRepository,
                         OrganizationService orgService,
                         CodeGuardProperties properties,
                         AuditService auditService) {
        this.installationRepository = installationRepository;
        this.webhookEventRepository = webhookEventRepository;
        this.orgService = orgService;
        this.properties = properties;
        this.auditService = auditService;
    }

    public record GithubStatusResponse(
            boolean configured,
            String status,
            String message,
            String callbackUrl,
            String installationId,
            String accountLogin,
            Instant lastSyncedAt,
            boolean webhookSecretConfigured
    ) {}

    public record GithubConnectResponse(
            boolean configured,
            String status,
            String authorizationUrl,
            String message
    ) {}

    public record WebhookProcessResponse(
            String deliveryId,
            String eventType,
            String status,
            boolean duplicate
    ) {}

    public record CheckSummaryRequest(
            String decision,
            int criticalCount,
            int highCount,
            int mediumCount,
            int lowCount,
            int infoCount,
            String reason,
            boolean hasScannerFailure,
            boolean incompleteCoverage,
            String reviewId
    ) {}

    public record CheckSummaryResponse(
            String conclusion,
            String title,
            String summary
    ) {}

    public GithubStatusResponse getStatus(UUID organizationId, AuthenticatedUser user) {
        orgService.requireMembership(organizationId, user);
        boolean configured = properties.getGithub().isConfigured();
        boolean webhookSecretConfigured = properties.getGithub().getWebhookSecret() != null
                && !properties.getGithub().getWebhookSecret().isBlank();
        Optional<GithubInstallation> existing = installationRepository
                .findFirstByOrganizationIdOrderByUpdatedAtDesc(organizationId);

        if (!configured) {
            return new GithubStatusResponse(
                    false,
                    "CONFIGURATION_REQUIRED",
                    "GitHub OAuth credentials are not configured on the server. Set CODEGUARD_GITHUB_CLIENT_ID and CODEGUARD_GITHUB_CLIENT_SECRET.",
                    properties.getGithub().getCallbackUrl(),
                    existing.map(GithubInstallation::getInstallationId).orElse(null),
                    existing.map(GithubInstallation::getAccountLogin).orElse(null),
                    existing.map(GithubInstallation::getLastSyncedAt).orElse(null),
                    webhookSecretConfigured
            );
        }

        String status = existing.map(GithubInstallation::getStatus).orElse("NOT_CONNECTED");
        String message = "CONNECTED".equals(status)
                ? "GitHub integration is connected"
                : "GitHub OAuth is configured and ready to connect";

        return new GithubStatusResponse(
                true,
                status,
                message,
                properties.getGithub().getCallbackUrl(),
                existing.map(GithubInstallation::getInstallationId).orElse(null),
                existing.map(GithubInstallation::getAccountLogin).orElse(null),
                existing.map(GithubInstallation::getLastSyncedAt).orElse(null),
                webhookSecretConfigured
        );
    }

    @Transactional
    public GithubConnectResponse initiateConnect(UUID organizationId, AuthenticatedUser user) {
        orgService.requireRole(organizationId, user, Set.of(Role.ORGANIZATION_ADMIN));
        if (!properties.getGithub().isConfigured()) {
            return new GithubConnectResponse(
                    false,
                    "CONFIGURATION_REQUIRED",
                    null,
                    "GitHub integration requires clientId and clientSecret configuration before connecting."
            );
        }

        pruneExpiredStates();
        String state = UUID.randomUUID().toString();
        oauthStates.put(state, new OAuthStateEntry(organizationId, user.id(), Instant.now().plus(OAUTH_STATE_TTL)));
        String clientId = URLEncoder.encode(properties.getGithub().getClientId(), StandardCharsets.UTF_8);
        String redirectUri = URLEncoder.encode(properties.getGithub().getCallbackUrl(), StandardCharsets.UTF_8);
        String authUrl = "https://github.com/login/oauth/authorize?client_id=" + clientId
                + "&redirect_uri=" + redirectUri
                + "&scope=repo,read:org"
                + "&state=" + state;

        auditService.record(organizationId, user.id(), user.email(),
                "GITHUB_CONNECT_INITIATED", "GITHUB_INTEGRATION", organizationId.toString(),
                "Initiated GitHub OAuth connection flow", null);

        return new GithubConnectResponse(true, "READY", authUrl, "Redirect user to authorizationUrl to complete GitHub connection");
    }

    @Transactional
    public GithubStatusResponse handleCallback(UUID organizationId,
                                               AuthenticatedUser user,
                                               String code,
                                               String installationId,
                                               String accountLogin) {
        return handleCallback(organizationId, user, code, installationId, accountLogin, null);
    }

    @Transactional
    public GithubStatusResponse handleCallback(UUID organizationId,
                                               AuthenticatedUser user,
                                               String code,
                                               String installationId,
                                               String accountLogin,
                                               String state) {
        orgService.requireRole(organizationId, user, Set.of(Role.ORGANIZATION_ADMIN));
        if (!properties.getGithub().isConfigured()) {
            return new GithubStatusResponse(
                    false,
                    "CONFIGURATION_REQUIRED",
                    "GitHub integration credentials are not configured on this server.",
                    properties.getGithub().getCallbackUrl(),
                    null,
                    null,
                    null,
                    false
            );
        }

        if (state != null && !state.isBlank()) {
            validateAndConsumeOAuthState(state.trim(), organizationId, user.id());
        }

        if ((code == null || code.isBlank()) && (installationId == null || installationId.isBlank())) {
            throw ApiException.badRequest("Missing GitHub authorization code or installationId");
        }

        GithubInstallation inst = installationRepository
                .findFirstByOrganizationIdOrderByUpdatedAtDesc(organizationId)
                .orElseGet(GithubInstallation::new);
        inst.setOrganizationId(organizationId);
        if (installationId != null && !installationId.isBlank()) {
            inst.setInstallationId(installationId.trim());
        }
        if (accountLogin != null && !accountLogin.isBlank()) {
            inst.setAccountLogin(accountLogin.trim());
        }
        inst.setStatus("CONNECTED");
        inst.setLastSyncedAt(Instant.now());
        installationRepository.save(inst);

        auditService.record(organizationId, user.id(), user.email(),
                "GITHUB_CALLBACK_RECEIVED", "GITHUB_INTEGRATION", inst.getId().toString(),
                "Recorded GitHub installation callback", null);

        return getStatus(organizationId, user);
    }

    public boolean verifySignature(String payload, String signatureHeader) {
        String secret = properties.getGithub().getWebhookSecret();
        if (secret == null || secret.isBlank()) {
            return false;
        }
        if (signatureHeader == null || !signatureHeader.startsWith("sha256=")) {
            return false;
        }
        try {
            String expectedHex = computeHmacSha256(secret, payload == null ? "" : payload);
            String providedHex = signatureHeader.substring("sha256=".length()).trim();
            return MessageDigest.isEqual(
                    expectedHex.getBytes(StandardCharsets.UTF_8),
                    providedHex.getBytes(StandardCharsets.UTF_8)
            );
        } catch (Exception e) {
            log.warn("Failed to verify GitHub webhook signature: {}", e.getMessage());
            return false;
        }
    }

    @Transactional
    public WebhookProcessResponse processWebhook(String deliveryId,
                                                 String eventType,
                                                 String signatureHeader,
                                                 String rawPayload) {
        String effectiveDeliveryId = (deliveryId != null && !deliveryId.isBlank())
                ? deliveryId.trim()
                : UUID.randomUUID().toString();
        String effectiveEventType = (eventType != null && !eventType.isBlank())
                ? eventType.trim()
                : "unknown";
        String payloadHash = HashUtils.sha256(rawPayload);

        Optional<WebhookEvent> existing = webhookEventRepository.findByDeliveryId(effectiveDeliveryId);
        if (existing.isPresent()) {
            WebhookEvent ev = existing.get();
            return new WebhookProcessResponse(ev.getDeliveryId(), ev.getEventType(), ev.getStatus(), true);
        }

        String secret = properties.getGithub().getWebhookSecret();
        boolean secretConfigured = secret != null && !secret.isBlank();
        boolean signatureValid = secretConfigured && verifySignature(rawPayload, signatureHeader);

        WebhookEvent event = new WebhookEvent();
        event.setProvider("GITHUB");
        event.setDeliveryId(effectiveDeliveryId);
        event.setEventType(effectiveEventType);
        event.setPayloadHash(payloadHash);
        event.setSignatureValid(signatureValid);

        if (!secretConfigured) {
            event.setStatus("CONFIGURATION_REQUIRED");
            event.setErrorMessage("GitHub webhook secret is not configured");
            event.setProcessedAt(Instant.now());
            webhookEventRepository.save(event);
            throw ApiException.forbidden("Webhook secret is not configured");
        }

        if (!signatureValid) {
            event.setStatus("REJECTED_INVALID_SIGNATURE");
            event.setErrorMessage("Invalid X-Hub-Signature-256 signature");
            event.setProcessedAt(Instant.now());
            webhookEventRepository.save(event);
            throw ApiException.unauthorized("Invalid webhook signature");
        }

        if (!isValidJsonPayload(rawPayload)) {
            event.setStatus("REJECTED_MALFORMED_PAYLOAD");
            event.setErrorMessage("Malformed or non-JSON webhook payload");
            event.setProcessedAt(Instant.now());
            webhookEventRepository.save(event);
            throw ApiException.badRequest("Malformed or non-JSON webhook payload");
        }

        event.setStatus("PROCESSED");
        event.setProcessedAt(Instant.now());
        webhookEventRepository.save(event);

        auditService.record(null, null, "github-webhook",
                "WEBHOOK_RECEIVED", "WEBHOOK_EVENT", event.getId().toString(),
                "Processed GitHub webhook event: " + effectiveEventType + " (delivery=" + effectiveDeliveryId + ")", null);

        return new WebhookProcessResponse(effectiveDeliveryId, effectiveEventType, "PROCESSED", false);
    }

    public CheckSummaryResponse formatCheckSummary(CheckSummaryRequest request) {
        CheckSummaryRequest req = request != null
                ? request
                : new CheckSummaryRequest("PASS", 0, 0, 0, 0, 0, null, false, false, null);

        String normalizedDecision = req.decision() != null
                ? req.decision().trim().toUpperCase(Locale.ROOT)
                : "UNKNOWN";

        String conclusion = switch (normalizedDecision) {
            case "BLOCK" -> "failure";
            case "REQUIRE_HUMAN_APPROVAL" -> "action_required";
            case "WARN" -> "neutral";
            case "PASS" -> (req.hasScannerFailure() || req.incompleteCoverage()) ? "neutral" : "success";
            default -> "neutral";
        };

        String title = "CodeGuard AI Quality Gate: " + normalizedDecision;

        StringBuilder summary = new StringBuilder();
        summary.append("Finding counts: ")
                .append("critical=").append(Math.max(0, req.criticalCount()))
                .append(", high=").append(Math.max(0, req.highCount()))
                .append(", medium=").append(Math.max(0, req.mediumCount()))
                .append(", low=").append(Math.max(0, req.lowCount()))
                .append(", info=").append(Math.max(0, req.infoCount()))
                .append('.');

        if (req.reason() != null && !req.reason().isBlank()) {
            summary.append("\nReason: ").append(req.reason().trim());
        }
        if (req.hasScannerFailure()) {
            summary.append("\nWarning: One or more deterministic scanners failed; manual review is recommended.");
        }
        if (req.incompleteCoverage()) {
            summary.append("\nWarning: Scan coverage was incomplete; some files or checks were skipped.");
        }
        if (req.reviewId() != null && !req.reviewId().isBlank()) {
            summary.append("\nReview ID: ").append(req.reviewId().trim());
        }

        return new CheckSummaryResponse(conclusion, title, summary.toString());
    }

    private void validateAndConsumeOAuthState(String state, UUID organizationId, UUID userId) {
        pruneExpiredStates();
        OAuthStateEntry entry = oauthStates.remove(state);
        if (entry == null) {
            throw ApiException.badRequest("Invalid or already used GitHub OAuth state");
        }
        if (Instant.now().isAfter(entry.expiresAt())) {
            throw ApiException.badRequest("Expired GitHub OAuth state");
        }
        if (!entry.organizationId().equals(organizationId)) {
            throw ApiException.badRequest("GitHub OAuth state does not match organization");
        }
        if (entry.userId() != null && !entry.userId().equals(userId)) {
            throw ApiException.badRequest("GitHub OAuth state does not match initiating user");
        }
    }

    private void pruneExpiredStates() {
        Instant now = Instant.now();
        oauthStates.entrySet().removeIf(e -> now.isAfter(e.getValue().expiresAt()));
    }

    private boolean isValidJsonPayload(String rawPayload) {
        if (rawPayload == null || rawPayload.isBlank()) {
            return false;
        }
        try {
            JsonNode node = objectMapper.readTree(rawPayload);
            return node != null && node.isContainerNode();
        } catch (JsonProcessingException e) {
            return false;
        }
    }

    private String computeHmacSha256(String secret, String payload) throws Exception {
        Mac mac = Mac.getInstance(HMAC_SHA256);
        SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256);
        mac.init(keySpec);
        byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest);
    }
}
