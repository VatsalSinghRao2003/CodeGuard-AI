package com.codeguard.common;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Fails fast on startup in the {@code prod} profile when security-critical configuration is unsafe.
 */
@Component
@Profile("prod")
public class ProductionConfigValidator implements ApplicationRunner {
    private static final int MIN_JWT_SECRET_BYTES = 32;
    private static final List<String> FORBIDDEN_SECRET_MARKERS = List.of("dev-only", "change-me", "replace-with");
    private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1", "::1", "[::1]");

    private final CodeGuardProperties properties;

    public ProductionConfigValidator(CodeGuardProperties properties) {
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        validateJwtSecret(properties.getSecurity().getJwtSecret());
        validateCorsOrigins(properties.getCors().getAllowedOrigins());
        validateAiLocalOnly(properties.getAi());
    }

    private void validateJwtSecret(String jwtSecret) {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            throw new IllegalStateException("Production configuration error: codeguard.security.jwt-secret must not be blank");
        }
        if (jwtSecret.getBytes(StandardCharsets.UTF_8).length < MIN_JWT_SECRET_BYTES) {
            throw new IllegalStateException(
                    "Production configuration error: codeguard.security.jwt-secret must be at least " + MIN_JWT_SECRET_BYTES + " bytes"
            );
        }
        String lower = jwtSecret.toLowerCase(Locale.ROOT);
        for (String marker : FORBIDDEN_SECRET_MARKERS) {
            if (lower.contains(marker)) {
                throw new IllegalStateException(
                        "Production configuration error: codeguard.security.jwt-secret must not contain placeholder value '" + marker + "'"
                );
            }
        }
    }

    private void validateCorsOrigins(List<String> allowedOrigins) {
        if (allowedOrigins == null) return;
        for (String origin : allowedOrigins) {
            if (origin != null && origin.contains("*")) {
                throw new IllegalStateException(
                        "Production configuration error: codeguard.cors.allowed-origins must not contain wildcard '*'"
                );
            }
        }
    }

    private void validateAiLocalOnly(CodeGuardProperties.Ai ai) {
        if (ai == null || !ai.isLocalOnly()) return;
        if (!"openai".equalsIgnoreCase(ai.getProvider())) return;

        String baseUrl = ai.getOpenai() != null ? ai.getOpenai().getBaseUrl() : null;
        if (!isLocalUrl(baseUrl)) {
            throw new IllegalStateException(
                    "Production configuration error: codeguard.ai.local-only=true forbids non-local OpenAI base URL '" + baseUrl + "'"
            );
        }
    }

    private boolean isLocalUrl(String url) {
        if (url == null || url.isBlank()) return false;
        try {
            String host = URI.create(url.trim()).getHost();
            return host != null && LOCAL_HOSTS.contains(host.toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
