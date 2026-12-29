package com.codeguard.ai;

import com.codeguard.common.CodeGuardProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
public class OpenAiCompatibleProvider implements AiProviderClient {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleProvider.class);

    private final CodeGuardProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public OpenAiCompatibleProvider(CodeGuardProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    @Override
    public String providerName() {
        return "openai";
    }

    @Override
    public boolean isAvailable() {
        String apiKey = properties.getAi().getOpenai().getApiKey();
        String baseUrl = properties.getAi().getOpenai().getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            return false;
        }
        if (properties.getAi().isLocalOnly() && !isLocalEndpoint(baseUrl)) {
            log.info("OpenAI-compatible provider blocked because codeguard.ai.local-only=true and endpoint {} is external", baseUrl);
            return false;
        }
        // Local OpenAI-compatible servers (e.g., vLLM / LM Studio) may not require a real key
        return isLocalEndpoint(baseUrl) || (apiKey != null && !apiKey.isBlank());
    }

    @Override
    public String reviewCode(String systemPrompt, String userPrompt) {
        String baseUrl = trimTrailingSlash(properties.getAi().getOpenai().getBaseUrl());
        if (properties.getAi().isLocalOnly() && !isLocalEndpoint(baseUrl)) {
            throw new IllegalStateException("External AI call refused because localOnly mode is enabled");
        }

        String apiKey = properties.getAi().getOpenai().getApiKey();
        String model = properties.getAi().getOpenai().getModel();
        int timeoutSeconds = Math.max(5, properties.getAi().getTimeoutSeconds());
        int maxRetries = Math.max(0, Math.min(properties.getAi().getMaxRetries(), 3));

        Map<String, Object> payload = Map.of(
                "model", model,
                "temperature", 0.1,
                "response_format", Map.of("type", "json_object"),
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)
                )
        );

        Exception lastError = null;
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                String body = objectMapper.writeValueAsString(payload);
                HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl + "/chat/completions"))
                        .timeout(Duration.ofSeconds(timeoutSeconds))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body));
                if (apiKey != null && !apiKey.isBlank()) {
                    reqBuilder.header("Authorization", "Bearer " + apiKey);
                }

                HttpResponse<String> response = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() >= 200 && response.statusCode() < 300) {
                    JsonNode root = objectMapper.readTree(response.body());
                    return root.path("choices").path(0).path("message").path("content").asText("{\"findings\":[]}");
                }
                lastError = new IllegalStateException("OpenAI-compatible HTTP " + response.statusCode());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("OpenAI-compatible request interrupted", e);
            } catch (Exception e) {
                lastError = e;
                log.debug("OpenAI-compatible attempt {} failed: {}", attempt + 1, e.getMessage());
            }
        }
        throw new IllegalStateException("OpenAI-compatible request failed after retries: " +
                (lastError != null ? lastError.getMessage() : "unknown error"), lastError);
    }

    private boolean isLocalEndpoint(String baseUrl) {
        return OllamaAiProvider.isLocalEndpoint(baseUrl);
    }

    private String trimTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
