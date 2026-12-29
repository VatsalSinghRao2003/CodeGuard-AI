package com.codeguard.pullrequest;

import com.codeguard.auth.AuthenticatedUser;
import com.codeguard.pullrequest.PullRequestService.ChangedFileDto;
import com.codeguard.pullrequest.PullRequestService.CreatePullRequestCommand;
import com.codeguard.pullrequest.PullRequestService.PullRequestDetail;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class PullRequestController {
    private final PullRequestService pullRequestService;

    public PullRequestController(PullRequestService pullRequestService) {
        this.pullRequestService = pullRequestService;
    }

    public record CreatePullRequestPayload(
            @Min(1) int prNumber,
            @NotBlank @Size(max = 400) String title,
            String description,
            @Size(max = 150) String author,
            @NotBlank @Size(max = 150) String sourceBranch,
            @NotBlank @Size(max = 150) String targetBranch,
            @Size(max = 64) String headCommitSha,
            @Size(max = 64) String baseCommitSha,
            @Size(max = 30) String state,
            @Size(max = 500) String externalUrl,
            List<ChangedFileDto> changedFiles
    ) {}

    @GetMapping("/repositories/{repoId}/pull-requests")
    public List<PullRequest> listByRepository(@AuthenticationPrincipal AuthenticatedUser user,
                                              @PathVariable UUID repoId) {
        return pullRequestService.listByRepository(repoId, user);
    }

    @PostMapping("/repositories/{repoId}/pull-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public PullRequestDetail create(@AuthenticationPrincipal AuthenticatedUser user,
                                    @PathVariable UUID repoId,
                                    @Valid @RequestBody CreatePullRequestPayload req) {
        return pullRequestService.create(repoId, user, new CreatePullRequestCommand(
                req.prNumber(),
                req.title(),
                req.description(),
                req.author(),
                req.sourceBranch(),
                req.targetBranch(),
                req.headCommitSha(),
                req.baseCommitSha(),
                req.state(),
                req.externalUrl(),
                req.changedFiles()
        ));
    }

    @GetMapping("/pull-requests/{id}")
    public PullRequestDetail get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return pullRequestService.getDetail(id, user);
    }
}
