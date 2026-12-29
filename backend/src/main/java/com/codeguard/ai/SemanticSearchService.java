package com.codeguard.ai;

import com.codeguard.common.CodeGuardProperties;
import com.codeguard.common.SecretRedactor;
import com.codeguard.indexing.RepositoryChunk;
import com.codeguard.indexing.RepositoryChunkRepository;
import com.codeguard.repository.RepoEntity;
import com.codeguard.repository.RepoRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Tenant-isolated code retrieval service.
 * Uses Ollama vector embeddings with cosine similarity when available and chunk embeddings exist;
 * otherwise performs honest lexical token-overlap scoring and explicitly reports mode="LEXICAL_FALLBACK".
 */
@Service
public class SemanticSearchService {

    private static final Logger log = LoggerFactory.getLogger(SemanticSearchService.class);

    public static final String MODE_SEMANTIC_VECTOR = "SEMANTIC_VECTOR";
    public static final String MODE_LEXICAL_FALLBACK = "LEXICAL_FALLBACK";

    private static final int MAX_CANDIDATE_CHUNKS = 2000;
    private static final int MAX_SNIPPET_CHARS = 1200;

    public record SearchHit(
            UUID chunkId,
            UUID repositoryId,
            String filePath,
            String symbolName,
            String chunkType,
            int startLine,
            int endLine,
            String language,
            String snippet,
            double score
    ) {}

    public record SearchResponse(
            String query,
            String mode,
            String embeddingModel,
            int totalCandidates,
            List<SearchHit> hits
    ) {}

    private final RepositoryChunkRepository chunkRepository;
    private final RepoRepository repoRepository;
    private final OllamaAiProvider ollamaAiProvider;
    private final CodeGuardProperties properties;
    private final ObjectMapper objectMapper;

    public SemanticSearchService(
            RepositoryChunkRepository chunkRepository,
            RepoRepository repoRepository,
            OllamaAiProvider ollamaAiProvider,
            CodeGuardProperties properties,
            ObjectMapper objectMapper
    ) {
        this.chunkRepository = chunkRepository;
        this.repoRepository = repoRepository;
        this.ollamaAiProvider = ollamaAiProvider;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public SearchResponse search(UUID organizationId, UUID repositoryId, String query, int limit) {
        if (organizationId == null) {
            throw new IllegalArgumentException("organizationId is required for tenant-isolated search");
        }
        String normalizedQuery = query == null ? "" : query.trim();
        int safeLimit = Math.max(1, Math.min(limit, 50));
        if (normalizedQuery.isEmpty()) {
            return new SearchResponse(normalizedQuery, MODE_LEXICAL_FALLBACK, null, 0, List.of());
        }

        List<RepositoryChunk> candidates = loadTenantChunks(organizationId, repositoryId);
        if (candidates.isEmpty()) {
            return new SearchResponse(normalizedQuery, MODE_LEXICAL_FALLBACK, null, 0, List.of());
        }

        // Only attempt vector embeddings when at least one chunk has stored embeddings and Ollama is configured/available
        boolean hasStoredEmbeddings = candidates.stream()
                .anyMatch(c -> c.getEmbeddingJson() != null && !c.getEmbeddingJson().isBlank());

        if (hasStoredEmbeddings && isOllamaEmbeddingCandidate()) {
            List<Double> queryVector = ollamaAiProvider.embed(SecretRedactor.redact(normalizedQuery));
            if (!queryVector.isEmpty()) {
                List<SearchHit> vectorHits = scoreByCosineSimilarity(candidates, queryVector, safeLimit);
                if (!vectorHits.isEmpty()) {
                    return new SearchResponse(
                            normalizedQuery,
                            MODE_SEMANTIC_VECTOR,
                            properties.getAi().getOllama().getEmbeddingModel(),
                            candidates.size(),
                            vectorHits
                    );
                }
            }
        }

        // Honest lexical fallback when embeddings are unavailable or not yet indexed
        List<SearchHit> lexicalHits = scoreByLexicalOverlap(candidates, normalizedQuery, safeLimit);
        return new SearchResponse(
                normalizedQuery,
                MODE_LEXICAL_FALLBACK,
                null,
                candidates.size(),
                lexicalHits
        );
    }

    private List<RepositoryChunk> loadTenantChunks(UUID organizationId, UUID repositoryId) {
        List<RepositoryChunk> collected = new ArrayList<>();
        if (repositoryId != null) {
            collected.addAll(chunkRepository.findByOrganizationIdAndRepositoryId(organizationId, repositoryId));
        } else {
            List<RepoEntity> repos = repoRepository.findByOrganizationIdOrderByUpdatedAtDesc(organizationId);
            for (RepoEntity repo : repos) {
                if (collected.size() >= MAX_CANDIDATE_CHUNKS) {
                    break;
                }
                List<RepositoryChunk> repoChunks = chunkRepository.findByOrganizationIdAndRepositoryId(organizationId, repo.getId());
                for (RepositoryChunk chunk : repoChunks) {
                    if (organizationId.equals(chunk.getOrganizationId())) {
                        collected.add(chunk);
                        if (collected.size() >= MAX_CANDIDATE_CHUNKS) {
                            break;
                        }
                    }
                }
            }
        }
        return collected;
    }

    private boolean isOllamaEmbeddingCandidate() {
        String provider = properties.getAi().getProvider();
        return "ollama".equalsIgnoreCase(provider) && ollamaAiProvider.isAvailable();
    }

    private List<SearchHit> scoreByCosineSimilarity(
            List<RepositoryChunk> candidates,
            List<Double> queryVector,
            int limit
    ) {
        List<SearchHit> scored = new ArrayList<>();
        for (RepositoryChunk chunk : candidates) {
            List<Double> chunkVector = parseEmbeddingJson(chunk.getEmbeddingJson());
            if (chunkVector.isEmpty() || chunkVector.size() != queryVector.size()) {
                continue;
            }
            double similarity = cosineSimilarity(queryVector, chunkVector);
            if (similarity > 0.0) {
                scored.add(toHit(chunk, roundScore(similarity)));
            }
        }
        scored.sort(Comparator.comparingDouble(SearchHit::score).reversed());
        return scored.size() > limit ? scored.subList(0, limit) : scored;
    }

    private List<SearchHit> scoreByLexicalOverlap(
            List<RepositoryChunk> candidates,
            String query,
            int limit
    ) {
        Set<String> queryTokens = tokenize(query);
        if (queryTokens.isEmpty()) {
            return List.of();
        }
        String queryLower = query.toLowerCase(Locale.ROOT);

        List<SearchHit> scored = new ArrayList<>();
        for (RepositoryChunk chunk : candidates) {
            String content = chunk.getContent() == null ? "" : chunk.getContent();
            String filePath = chunk.getFilePath() == null ? "" : chunk.getFilePath();
            String symbolName = chunk.getSymbolName() == null ? "" : chunk.getSymbolName();

            Set<String> docTokens = tokenize(filePath + " " + symbolName + " " + content);
            if (docTokens.isEmpty()) {
                continue;
            }

            int overlap = 0;
            for (String token : queryTokens) {
                if (docTokens.contains(token)) {
                    overlap++;
                }
            }
            if (overlap == 0) {
                continue;
            }

            double coverage = (double) overlap / queryTokens.size();
            double symbolBoost = (!symbolName.isEmpty() && symbolName.toLowerCase(Locale.ROOT).contains(queryLower)) ? 0.25 : 0.0;
            double pathBoost = filePath.toLowerCase(Locale.ROOT).contains(queryLower) ? 0.15 : 0.0;
            double exactPhraseBoost = content.toLowerCase(Locale.ROOT).contains(queryLower) ? 0.20 : 0.0;

            double rawScore = Math.min(1.0, coverage * 0.70 + symbolBoost + pathBoost + exactPhraseBoost);
            scored.add(toHit(chunk, roundScore(rawScore)));
        }
        scored.sort(Comparator.comparingDouble(SearchHit::score).reversed());
        return scored.size() > limit ? scored.subList(0, limit) : scored;
    }

    private SearchHit toHit(RepositoryChunk chunk, double score) {
        String redacted = SecretRedactor.redact(chunk.getContent() == null ? "" : chunk.getContent());
        String snippet = redacted.length() > MAX_SNIPPET_CHARS
                ? redacted.substring(0, MAX_SNIPPET_CHARS) + "\n... [truncated]"
                : redacted;
        return new SearchHit(
                chunk.getId(),
                chunk.getRepositoryId(),
                chunk.getFilePath(),
                chunk.getSymbolName(),
                chunk.getChunkType(),
                chunk.getStartLine(),
                chunk.getEndLine(),
                chunk.getLanguage(),
                snippet,
                score
        );
    }

    private List<Double> parseEmbeddingJson(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            JsonNode node = objectMapper.readTree(json);
            if (!node.isArray() || node.isEmpty()) {
                return List.of();
            }
            List<Double> values = new ArrayList<>(node.size());
            for (JsonNode item : node) {
                if (!item.isNumber()) {
                    return List.of();
                }
                values.add(item.asDouble());
            }
            return values;
        } catch (Exception e) {
            log.debug("Failed to parse chunk embedding JSON: {}", e.getMessage());
            return List.of();
        }
    }

    static double cosineSimilarity(List<Double> a, List<Double> b) {
        if (a.size() != b.size() || a.isEmpty()) {
            return 0.0;
        }
        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.size(); i++) {
            double x = a.get(i);
            double y = b.get(i);
            dot += x * y;
            normA += x * x;
            normB += y * y;
        }
        if (normA == 0.0 || normB == 0.0) {
            return 0.0;
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    static Set<String> tokenize(String text) {
        Set<String> tokens = new HashSet<>();
        if (text == null || text.isBlank()) {
            return tokens;
        }
        // Split camelCase and non-alphanumeric separators
        String expanded = text.replaceAll("([a-z])([A-Z])", "$1 $2");
        String[] parts = expanded.toLowerCase(Locale.ROOT).split("[^a-z0-9_]+");
        for (String part : parts) {
            if (part.length() >= 2) {
                tokens.add(part);
            }
        }
        return tokens;
    }

    private double roundScore(double score) {
        return Math.round(score * 10000.0) / 10000.0;
    }
}
