package com.codeguard.organization;

import com.codeguard.audit.AuditLog;
import com.codeguard.auth.AuthenticatedUser;
import com.codeguard.common.Enums.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/organizations")
public class OrganizationController {
    private final OrganizationService orgService;

    public OrganizationController(OrganizationService orgService) {
        this.orgService = orgService;
    }

    public record CreateOrgRequest(@NotBlank @Size(max = 150) String name, @Size(max = 500) String description) {}
    public record UpdateOrgRequest(@Size(max = 150) String name, @Size(max = 500) String description) {}
    public record AddMemberRequest(@NotBlank @Email String email, Role role) {}

    @GetMapping
    public List<Organization> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return orgService.listForUser(user);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Organization create(@AuthenticationPrincipal AuthenticatedUser user,
                               @Valid @RequestBody CreateOrgRequest req) {
        return orgService.createOrganization(user.id(), user.email(), req.name(), req.description());
    }

    @GetMapping("/{id}")
    public Organization get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return orgService.requireMembership(id, user);
    }

    @PutMapping("/{id}")
    public Organization update(@AuthenticationPrincipal AuthenticatedUser user,
                               @PathVariable UUID id,
                               @Valid @RequestBody UpdateOrgRequest req) {
        return orgService.updateOrganization(id, user, req.name(), req.description());
    }

    @GetMapping("/{id}/members")
    public List<Map<String, Object>> members(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return orgService.listMembers(id, user);
    }

    @PostMapping("/{id}/members")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> addMember(@AuthenticationPrincipal AuthenticatedUser user,
                                         @PathVariable UUID id,
                                         @Valid @RequestBody AddMemberRequest req) {
        return orgService.addMember(id, user, req.email(), req.role());
    }

    @GetMapping("/{id}/audit-logs")
    public List<AuditLog> auditLogs(@AuthenticationPrincipal AuthenticatedUser user,
                                    @PathVariable UUID id,
                                    @RequestParam(defaultValue = "50") int size) {
        return orgService.getAuditLogs(id, user, size);
    }
}
