package com.codeguard.ai;

import com.codeguard.auth.AuthenticatedUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/ai")
public class AiAssistantController {

    private final AiAssistantService aiAssistantService;

    public AiAssistantController(AiAssistantService aiAssistantService) {
        this.aiAssistantService = aiAssistantService;
    }

    @GetMapping("/status")
    public AiAssistantService.AiStatusResponse status() {
        return aiAssistantService.getStatus();
    }

    @PostMapping("/explain")
    public AiAssistantService.ExplainResponse explain(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody AiAssistantService.ExplainRequest request
    ) {
        return aiAssistantService.explain(user, request);
    }

    @PostMapping("/fix-suggestion")
    public AiAssistantService.FixSuggestionResponse fixSuggestion(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody AiAssistantService.FixSuggestionRequest request
    ) {
        return aiAssistantService.suggestFix(user, request);
    }

    @PostMapping("/generate-tests")
    public AiAssistantService.TestGenResponse generateTests(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody AiAssistantService.TestGenRequest request
    ) {
        return aiAssistantService.generateTests(user, request);
    }

    @PostMapping("/qa")
    public AiAssistantService.RepoQaResponse qa(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody AiAssistantService.RepoQaRequest request
    ) {
        return aiAssistantService.answerQuestion(user, request);
    }

    public record SearchRequest(
            UUID organizationId,
            UUID repositoryId,
            String query,
            Integer limit
    ) {}

    @GetMapping("/search")
    public SemanticSearchService.SearchResponse search(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) UUID repositoryId,
            @RequestParam String query,
            @RequestParam(defaultValue = "10") int limit
    ) {
        return aiAssistantService.search(user, organizationId, repositoryId, query, limit);
    }

    @PostMapping("/search")
    public SemanticSearchService.SearchResponse searchPost(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody SearchRequest request
    ) {
        return aiAssistantService.search(
                user,
                request.organizationId(),
                request.repositoryId(),
                request.query(),
                request.limit() != null ? request.limit() : 10
        );
    }
}
