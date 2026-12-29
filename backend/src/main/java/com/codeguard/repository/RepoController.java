package com.codeguard.repository;

import com.codeguard.auth.AuthenticatedUser;
import com.codeguard.repository.RepoService.CreateRepoRequest;
import com.codeguard.repository.RepoService.UpdateRepoRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/repositories")
public class RepoController {
    private final RepoService repoService;

    public RepoController(RepoService repoService) {
        this.repoService = repoService;
    }

    public record CreateRepoPayload(
            UUID organizationId,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 300) String fullName,
            @Size(max = 40) String provider,
            @Size(max = 500) String cloneUrl,
            @Size(max = 120) String defaultBranch,
            @Size(max = 60) String primaryLanguage,
            @Size(max = 1000) String description,
            @Size(max = 30) String visibility
    ) {}

    public record UpdateRepoPayload(
            @Size(max = 200) String name,
            @Size(max = 120) String defaultBranch,
            @Size(max = 60) String primaryLanguage,
            @Size(max = 1000) String description,
            @Size(max = 30) String visibility,
            @Size(max = 40) String status
    ) {}

    @GetMapping
    public List<RepoEntity> list(@AuthenticationPrincipal AuthenticatedUser user,
                                 @RequestParam(required = false) UUID organizationId) {
        return repoService.listForUser(user, organizationId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RepoEntity create(@AuthenticationPrincipal AuthenticatedUser user,
                             @Valid @RequestBody CreateRepoPayload req) {
        return repoService.create(user, new CreateRepoRequest(
                req.organizationId(),
                req.name(),
                req.fullName(),
                req.provider(),
                req.cloneUrl(),
                req.defaultBranch(),
                req.primaryLanguage(),
                req.description(),
                req.visibility()
        ));
    }

    @GetMapping("/{id}")
    public RepoEntity get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return repoService.requireAccess(id, user);
    }

    @PutMapping("/{id}")
    public RepoEntity update(@AuthenticationPrincipal AuthenticatedUser user,
                             @PathVariable UUID id,
                             @Valid @RequestBody UpdateRepoPayload req) {
        return repoService.update(id, user, new UpdateRepoRequest(
                req.name(),
                req.defaultBranch(),
                req.primaryLanguage(),
                req.description(),
                req.visibility(),
                req.status()
        ));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        repoService.delete(id, user);
    }
}
