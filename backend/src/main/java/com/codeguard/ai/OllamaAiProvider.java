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
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class OllamaAiProvider implements AiProviderClient {

    private static final Logger log = LoggerFactory.getLogger(OllamaAiProvider.class);

    private final CodeGuardProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public OllamaAiProvider(CodeGuardProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    @Override
    public String providerName() {
        return "ollama";
    }

    @Override
    public boolean isAvailable() {
        String baseUrl = properties.getAi().getOllama().getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            return false;
        }
        if (properties.getAi().isLocalOnly() && !isLocalEndpoint(baseUrl)) {
            log.info("Ollama provider blocked because codeguard.ai.local-only=true and endpoint {} is external", baseUrl);
            return false;
        }
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(trimTrailingSlash(baseUrl) + "/api/tags"))
                    .timeout(Duration.ofSeconds(3))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() >= 200 && response.statusCode() < 300;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.debug("Ollama availability check interrupted for {}", baseUrl);
            return false;
        } catch (HttpTimeoutException e) {
            log.debug("Ollama availability check timed out at {}", baseUrl);
            return false;
        } catch (Exception e) {
            log.debug("Ollama not reachable at {}: {}", baseUrl, e.getMessage());
            return false;
        }
    }

    /**
     * Queries Ollama's /api/tags endpoint and returns the actual installed model names.
     * Returns an empty list if Ollama is unreachable, blocked by localOnly, or returns invalid data.
     */
    public List<String> listModels() {
        String baseUrl = properties.getAi().getOllama().getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            return List.of();
        }
        if (properties.getAi().isLocalOnly() && !isLocalEndpoint(baseUrl)) {
            log.info("Ollama listModels blocked because codeguard.ai.local-only=true and endpoint {} is external", baseUrl);
            return List.of();
        }
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(trimTrailingSlash(baseUrl) + "/api/tags"))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.debug("Ollama /api/tags returned HTTP {}", response.statusCode());
                return List.of();
            }
            JsonNode root = objectMapper.readTree(response.body());
            JsonNode modelsNode = root.path("models");
            if (!modelsNode.isArray()) {
                return List.of();
            }
            List<String> models = new ArrayList<>();
            for (JsonNode modelNode : modelsNode) {
                String name = modelNode.path("name").asText("").trim();
                if (!name.isEmpty()) {
                    models.add(name);
                }
            }
            return List.copyOf(models);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.debug("Ollama listModels interrupted");
            return List.of();
        } catch (HttpTimeoutException e) {
            log.debug("Ollama listModels timed out at {}", baseUrl);
            return List.of();
        } catch (Exception e) {
            log.debug("Failed to list Ollama models from {}: {}", baseUrl, e.getMessage());
            return List.of();
        }
    }

    /**
     * Generates an embedding vector via Ollama's /api/embeddings endpoint using the configured embedding model.
     * Returns an empty list cleanly if unavailable, blocked by localOnly, or on any error.
     */
    public List<Double> embed(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        String baseUrl = properties.getAi().getOllama().getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            return List.of();
        }
        if (properties.getAi().isLocalOnly() && !isLocalEndpoint(baseUrl)) {
            log.info("Ollama embed blocked because codeguard.ai.local-only=true and endpoint {} is external", baseUrl);
            return List.of();
        }

        String embeddingModel = properties.getAi().getOllama().getEmbeddingModel();
        if (embeddingModel == null || embeddingModel.isBlank()) {
            return List.of();
        }
        int timeoutSeconds = Math.max(5, Math.min(properties.getAi().getTimeoutSeconds(), 30));

        try {
            String body = objectMapper.writeValueAsString(Map.of(
                    "model", embeddingModel,
                    "prompt", text
            ));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(trimTrailingSlash(baseUrl) + "/api/embeddings"))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.debug("Ollama /api/embeddings returned HTTP {}", response.statusCode());
                return List.of();
            }
            JsonNode root = objectMapper.readTree(response.body());
            JsonNode embeddingNode = root.path("embedding");
            if (!embeddingNode.isArray() || embeddingNode.isEmpty()) {
                return List.of();
            }
            List<Double> vector = new ArrayList<>(embeddingNode.size());
            for (JsonNode val : embeddingNode) {
                if (val.isNumber()) {
                    vector.add(val.asDouble());
                } else {
                    return List.of();
                }
            }
            return List.copyOf(vector);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.debug("Ollama embed interrupted");
            return List.of();
        } catch (HttpTimeoutException e) {
            log.debug("Ollama embed timed out at {}", baseUrl);
            return List.of();
        } catch (Exception e) {
            log.debug("Ollama embed failed: {}", e.getMessage());
            return List.of();
        }
    }

    @Override
    public String reviewCode(String systemPrompt, String userPrompt) {
        return chat(systemPrompt, userPrompt, true);
    }

    /**
     * Calls Ollama's /api/chat endpoint with optional JSON output mode.
     * Enforces localOnly policy and handles timeouts and thread interruption cleanly.
     */
    public String chat(String systemPrompt, String userPrompt, boolean jsonMode) {
        String rawBaseUrl = properties.getAi().getOllama().getBaseUrl();
        if (rawBaseUrl == null || rawBaseUrl.isBlank()) {
            throw new IllegalStateException("Ollama base URL is not configured");
        }
        String baseUrl = trimTrailingSlash(rawBaseUrl);
        if (properties.getAi().isLocalOnly() && !isLocalEndpoint(baseUrl)) {
            throw new IllegalStateException("External Ollama call refused because localOnly mode is enabled");
        }

        String model = properties.getAi().getOllama().getModel();
        int timeoutSeconds = Math.max(5, properties.getAi().getTimeoutSeconds());
        int maxRetries = Math.max(0, Math.min(properties.getAi().getMaxRetries(), 3));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", model);
        payload.put("stream", false);
        if (jsonMode) {
            payload.put("format", "json");
        }
        payload.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt == null ? "" : systemPrompt),
                Map.of("role", "user", "content", userPrompt == null ? "" : userPrompt)
        ));

        Exception lastError = null;
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                String body = objectMapper.writeValueAsString(payload);
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl + "/api/chat"))
                        .timeout(Duration.ofSeconds(timeoutSeconds))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() >= 200 && response.statusCode() < 300) {
                    JsonNode root = objectMapper.readTree(response.body());
                    String fallback = jsonMode ? "{\"findings\":[]}" : "";
                    return root.path("message").path("content").asText(fallback);
                }
                lastError = new IllegalStateException("Ollama HTTP " + response.statusCode());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Ollama request interrupted", e);
            } catch (HttpTimeoutException e) {
                lastError = e;
                log.debug("Ollama attempt {} timed out after {}s", attempt + 1, timeoutSeconds);
            } catch (Exception e) {
                lastError = e;
                log.debug("Ollama attempt {} failed: {}", attempt + 1, e.getMessage());
            }
        }
        throw new IllegalStateException("Ollama request failed after retries: " +
                (lastError != null ? lastError.getMessage() : "unknown error"), lastError);
    }

    static boolean isLocalEndpoint(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return false;
        }
        try {
            String host = URI.create(baseUrl.trim()).getHost();
            if (host == null) {
                return false;
            }
            String h = host.toLowerCase(Locale.ROOT);
            if (h.startsWith("[") && h.endsWith("]")) {
                h = h.substring(1, h.length() - 1);
            }
            return h.equals("localhost")
                    || h.equals("127.0.0.1")
                    || h.equals("::1")
                    || h.equals("ollama")
                    || h.endsWith(".local");
        } catch (Exception e) {
            return false;
        }
    }

    private String trimTrailingSlash(String url) {
        String trimmed = url.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
