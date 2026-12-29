package com.codeguard.auth;

import com.codeguard.auth.AuthService.AuthResponse;
import com.codeguard.auth.AuthService.MeResponse;
import com.codeguard.common.ApiResponse.MessageResponse;
import com.codeguard.common.CodeGuardProperties;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;
    private final CodeGuardProperties properties;

    public AuthController(AuthService authService, CodeGuardProperties properties) {
        this.authService = authService;
        this.properties = properties;
    }

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 8, max = 128) String password,
            @NotBlank @Size(max = 200) String fullName,
            @Size(max = 150) String organizationName
    ) {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {}

    public record RefreshRequest(@NotBlank String refreshToken) {}

    public record ForgotPasswordRequest(@NotBlank @Email String email) {}

    public record ResetPasswordRequest(
            @NotBlank String token,
            @NotBlank @Size(min = 8, max = 128) String newPassword
    ) {}

    public record VerifyEmailRequest(@NotBlank String token) {}

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest req, HttpServletRequest httpRequest) {
        return authService.register(req.email(), req.password(), req.fullName(), req.organizationName(), clientIp(httpRequest));
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req, HttpServletRequest httpRequest) {
        return authService.login(req.email(), req.password(), clientIp(httpRequest));
    }

    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest req) {
        return authService.refresh(req.refreshToken());
    }

    @PostMapping("/logout")
    public MessageResponse logout(@AuthenticationPrincipal AuthenticatedUser user, HttpServletRequest httpRequest) {
        authService.logout(user, clientIp(httpRequest));
        return new MessageResponse("Logged out successfully");
    }

    @PostMapping("/forgot-password")
    public MessageResponse forgotPassword(@Valid @RequestBody ForgotPasswordRequest req, HttpServletRequest httpRequest) {
        authService.forgotPassword(req.email(), clientIp(httpRequest));
        return new MessageResponse("If an account exists for that email, a password reset link has been queued.");
    }

    @PostMapping("/reset-password")
    public MessageResponse resetPassword(@Valid @RequestBody ResetPasswordRequest req, HttpServletRequest httpRequest) {
        authService.resetPassword(req.token(), req.newPassword(), clientIp(httpRequest));
        return new MessageResponse("Password has been reset successfully.");
    }

    @PostMapping("/verify-email")
    public MessageResponse verifyEmail(@Valid @RequestBody VerifyEmailRequest req, HttpServletRequest httpRequest) {
        authService.verifyEmail(req.token(), clientIp(httpRequest));
        return new MessageResponse("Email verified successfully.");
    }

    @GetMapping("/me")
    public MeResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
        return authService.me(user);
    }

    private String clientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        List<String> trustedProxies = properties.getSecurity().getTrustedProxies();
        if (remoteAddr != null && trustedProxies != null && trustedProxies.contains(remoteAddr)) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
        }
        return remoteAddr;
    }
}
