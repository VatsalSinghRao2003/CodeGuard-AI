package com.codeguard.auth;

import com.codeguard.audit.AuditService;
import com.codeguard.common.ApiException;
import com.codeguard.common.Enums.Role;
import com.codeguard.common.HashUtils;
import com.codeguard.organization.Organization;
import com.codeguard.organization.OrganizationService;
import com.codeguard.qualitygate.QualityGateService;
import com.codeguard.settings.SettingsService;
import com.codeguard.user.User;
import com.codeguard.user.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final LoginRateLimiter loginRateLimiter;
    private final OrganizationService orgService;
    private final QualityGateService qualityGateService;
    private final SettingsService settingsService;
    private final AuditService auditService;

    public AuthService(UserRepository userRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       JwtService jwtService,
                       PasswordEncoder passwordEncoder,
                       LoginRateLimiter loginRateLimiter,
                       OrganizationService orgService,
                       QualityGateService qualityGateService,
                       SettingsService settingsService,
                       AuditService auditService) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.loginRateLimiter = loginRateLimiter;
        this.orgService = orgService;
        this.qualityGateService = qualityGateService;
        this.settingsService = settingsService;
        this.auditService = auditService;
    }

    public record UserDto(
            UUID id,
            String email,
            String fullName,
            Role systemRole,
            boolean emailVerified,
            Instant lastLoginAt,
            Instant createdAt
    ) {}

    public record OrgSummaryDto(
            UUID id,
            String name,
            String slug,
            String planTier
    ) {}

    public record AuthResponse(
            String accessToken,
            String refreshToken,
            String tokenType,
            long expiresInMs,
            UserDto user,
            List<OrgSummaryDto> organizations
    ) {}

    public record MeResponse(
            UserDto user,
            List<OrgSummaryDto> organizations
    ) {}

    @Transactional
    public AuthResponse register(String email, String password, String fullName, String organizationName, String ipAddress) {
        String normalizedEmail = email.trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw ApiException.conflict("An account with this email already exists");
        }

        User user = new User();
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setFullName(fullName.trim());
        user.setSystemRole(Role.DEVELOPER);
        user.setEmailVerified(false);
        user.setActive(true);
        String rawVerifyToken = UUID.randomUUID().toString();
        user.setVerifyToken(HashUtils.sha256(rawVerifyToken));
        user.setLastLoginAt(Instant.now());
        user = userRepository.save(user);

        String orgName = (organizationName != null && !organizationName.isBlank())
                ? organizationName.trim()
                : user.getFullName() + "'s Workspace";
        Organization org = orgService.createOrganization(user.getId(), user.getEmail(), orgName, "Default workspace");
        qualityGateService.createDefaultPolicy(org.getId());
        settingsService.createDefaultSettings(org.getId());

        auditService.record(org.getId(), user.getId(), user.getEmail(),
                "USER_REGISTERED", "USER", user.getId().toString(),
                "Registered new user account", ipAddress);

        return issueTokens(user, List.of(toOrgSummary(org)));
    }

    @Transactional
    public AuthResponse login(String email, String password, String ipAddress) {
        String normalizedEmail = email.trim().toLowerCase();
        String rateKey = (ipAddress == null ? "unknown" : ipAddress) + ":" + normalizedEmail;
        if (!loginRateLimiter.allow(rateKey)) {
            throw ApiException.tooManyRequests("Too many login attempts. Please wait a minute and try again.");
        }

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> ApiException.unauthorized("Invalid email or password"));
        if (!user.isActive() || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw ApiException.unauthorized("Invalid email or password");
        }

        user.setLastLoginAt(Instant.now());
        userRepository.save(user);

        AuthenticatedUser principal = new AuthenticatedUser(user.getId(), user.getEmail(), user.getFullName(), user.getSystemRole());
        List<OrgSummaryDto> orgs = orgService.listForUser(principal).stream()
                .map(this::toOrgSummary)
                .toList();
        UUID defaultOrgId = orgs.isEmpty() ? null : orgs.get(0).id();

        auditService.record(defaultOrgId, user.getId(), user.getEmail(),
                "USER_LOGIN", "USER", user.getId().toString(),
                "User signed in", ipAddress);

        return issueTokens(user, orgs);
    }

    @Transactional
    public AuthResponse refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw ApiException.unauthorized("Refresh token is required");
        }
        String tokenHash = HashUtils.sha256(rawRefreshToken.trim());
        RefreshToken existing = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> ApiException.unauthorized("Invalid refresh token"));

        if (existing.isRevoked() || existing.getExpiresAt().isBefore(Instant.now())) {
            throw ApiException.unauthorized("Refresh token has expired or been revoked");
        }

        // Rotate refresh token
        existing.setRevoked(true);
        refreshTokenRepository.save(existing);

        User user = userRepository.findById(existing.getUserId())
                .orElseThrow(() -> ApiException.unauthorized("Account no longer exists"));
        if (!user.isActive()) {
            throw ApiException.unauthorized("Account is inactive");
        }

        AuthenticatedUser principal = new AuthenticatedUser(user.getId(), user.getEmail(), user.getFullName(), user.getSystemRole());
        List<OrgSummaryDto> orgs = orgService.listForUser(principal).stream()
                .map(this::toOrgSummary)
                .toList();

        return issueTokens(user, orgs);
    }

    @Transactional
    public void logout(AuthenticatedUser principal, String ipAddress) {
        if (principal == null) return;
        refreshTokenRepository.revokeAllByUserId(principal.id());
        auditService.record(null, principal.id(), principal.email(),
                "USER_LOGOUT", "USER", principal.id().toString(),
                "User logged out and refresh tokens were revoked", ipAddress);
    }

    @Transactional
    public void forgotPassword(String email, String ipAddress) {
        String normalizedEmail = email.trim().toLowerCase();
        userRepository.findByEmailIgnoreCase(normalizedEmail).ifPresent(user -> {
            String rawResetToken = UUID.randomUUID().toString();
            user.setResetToken(HashUtils.sha256(rawResetToken));
            user.setResetTokenExpiry(Instant.now().plus(1, ChronoUnit.HOURS));
            userRepository.save(user);
            auditService.record(null, user.getId(), user.getEmail(),
                    "PASSWORD_RESET_REQUESTED", "USER", user.getId().toString(),
                    "Password reset token generated", ipAddress);
        });
    }

    @Transactional
    public void resetPassword(String token, String newPassword, String ipAddress) {
        if (token == null || token.isBlank()) {
            throw ApiException.badRequest("Reset token is required");
        }
        User user = userRepository.findByResetToken(HashUtils.sha256(token.trim()))
                .orElseThrow(() -> ApiException.badRequest("Invalid or expired reset token"));
        if (user.getResetTokenExpiry() == null || user.getResetTokenExpiry().isBefore(Instant.now())) {
            throw ApiException.badRequest("Reset token has expired");
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setResetToken(null);
        user.setResetTokenExpiry(null);
        userRepository.save(user);
        refreshTokenRepository.revokeAllByUserId(user.getId());

        auditService.record(null, user.getId(), user.getEmail(),
                "PASSWORD_RESET_COMPLETED", "USER", user.getId().toString(),
                "Password reset completed and active sessions revoked", ipAddress);
    }

    @Transactional
    public void verifyEmail(String token, String ipAddress) {
        if (token == null || token.isBlank()) {
            throw ApiException.badRequest("Verification token is required");
        }
        User user = userRepository.findByVerifyToken(HashUtils.sha256(token.trim()))
                .orElseThrow(() -> ApiException.badRequest("Invalid verification token"));
        user.setEmailVerified(true);
        user.setVerifyToken(null);
        userRepository.save(user);

        auditService.record(null, user.getId(), user.getEmail(),
                "EMAIL_VERIFIED", "USER", user.getId().toString(),
                "Email address verified", ipAddress);
    }

    public MeResponse me(AuthenticatedUser principal) {
        User user = userRepository.findById(principal.id())
                .orElseThrow(() -> ApiException.unauthorized("User not found"));
        List<OrgSummaryDto> orgs = orgService.listForUser(principal).stream()
                .map(this::toOrgSummary)
                .toList();
        return new MeResponse(toUserDto(user), orgs);
    }

    private AuthResponse issueTokens(User user, List<OrgSummaryDto> orgs) {
        String accessToken = jwtService.generateAccessToken(user);
        String rawRefreshToken = jwtService.generateRefreshTokenValue();

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUserId(user.getId());
        refreshToken.setTokenHash(HashUtils.sha256(rawRefreshToken));
        refreshToken.setExpiresAt(jwtService.refreshExpiry());
        refreshToken.setRevoked(false);
        refreshTokenRepository.save(refreshToken);

        return new AuthResponse(
                accessToken,
                rawRefreshToken,
                "Bearer",
                jwtService.getAccessExpirationMs(),
                toUserDto(user),
                orgs
        );
    }

    private UserDto toUserDto(User u) {
        return new UserDto(
                u.getId(),
                u.getEmail(),
                u.getFullName(),
                u.getSystemRole(),
                u.isEmailVerified(),
                u.getLastLoginAt(),
                u.getCreatedAt()
        );
    }

    private OrgSummaryDto toOrgSummary(Organization org) {
        return new OrgSummaryDto(org.getId(), org.getName(), org.getSlug(), org.getPlanTier());
    }
}
