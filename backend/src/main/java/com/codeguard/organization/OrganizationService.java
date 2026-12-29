package com.codeguard.organization;

import com.codeguard.audit.AuditLog;
import com.codeguard.audit.AuditLogRepository;
import com.codeguard.audit.AuditService;
import com.codeguard.auth.AuthenticatedUser;
import com.codeguard.common.ApiException;
import com.codeguard.common.Enums.Role;
import com.codeguard.user.User;
import com.codeguard.user.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class OrganizationService {
    private final OrganizationRepository orgRepository;
    private final OrganizationMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final AuditLogRepository auditLogRepository;

    public OrganizationService(OrganizationRepository orgRepository,
                               OrganizationMemberRepository memberRepository,
                               UserRepository userRepository,
                               AuditService auditService,
                               AuditLogRepository auditLogRepository) {
        this.orgRepository = orgRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.auditLogRepository = auditLogRepository;
    }

    public List<UUID> getUserOrganizationIds(UUID userId) {
        return memberRepository.findByUserId(userId).stream()
                .map(OrganizationMember::getOrganizationId)
                .toList();
    }

    public List<Organization> listForUser(AuthenticatedUser user) {
        List<UUID> orgIds = getUserOrganizationIds(user.id());
        if (orgIds.isEmpty()) return List.of();
        return orgRepository.findAllById(orgIds);
    }

    public Organization requireMembership(UUID organizationId, AuthenticatedUser user) {
        if (user.systemRole() != Role.SUPER_ADMIN &&
                !memberRepository.existsByOrganizationIdAndUserId(organizationId, user.id())) {
            throw ApiException.forbidden("Access denied to organization " + organizationId);
        }
        return orgRepository.findById(organizationId)
                .orElseThrow(() -> ApiException.notFound("Organization not found"));
    }

    public void requireRole(UUID organizationId, AuthenticatedUser user, Set<Role> allowedRoles) {
        if (user.systemRole() == Role.SUPER_ADMIN) return;
        OrganizationMember member = memberRepository.findByOrganizationIdAndUserId(organizationId, user.id())
                .orElseThrow(() -> ApiException.forbidden("Not a member of this organization"));
        if (!allowedRoles.contains(member.getRole())) {
            throw ApiException.forbidden("Insufficient organization permissions");
        }
    }

    public UUID resolveDefaultOrganizationId(AuthenticatedUser user) {
        List<UUID> orgIds = getUserOrganizationIds(user.id());
        if (orgIds.isEmpty()) {
            throw ApiException.badRequest("User does not belong to any organization");
        }
        return orgIds.get(0);
    }

    @Transactional
    public Organization createOrganization(UUID creatorId, String creatorEmail, String name, String description) {
        String baseSlug = name.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        if (baseSlug.isBlank()) baseSlug = "org";
        String slug = baseSlug;
        int suffix = 1;
        while (orgRepository.existsBySlug(slug)) {
            slug = baseSlug + "-" + suffix++;
        }

        Organization org = new Organization();
        org.setName(name.trim());
        org.setSlug(slug);
        org.setDescription(description);
        org.setCreatedBy(creatorId);
        org = orgRepository.save(org);

        OrganizationMember member = new OrganizationMember();
        member.setOrganizationId(org.getId());
        member.setUserId(creatorId);
        member.setRole(Role.ORGANIZATION_ADMIN);
        memberRepository.save(member);

        auditService.record(org.getId(), creatorId, creatorEmail,
                "ORG_CREATED", "ORGANIZATION", org.getId().toString(),
                "Created organization: " + org.getName(), null);
        return org;
    }

    @Transactional
    public Organization updateOrganization(UUID orgId, AuthenticatedUser user, String name, String description) {
        requireRole(orgId, user, Set.of(Role.ORGANIZATION_ADMIN));
        Organization org = requireMembership(orgId, user);
        if (name != null && !name.isBlank()) org.setName(name.trim());
        if (description != null) org.setDescription(description);
        org = orgRepository.save(org);
        auditService.record(orgId, user.id(), user.email(),
                "ORG_UPDATED", "ORGANIZATION", orgId.toString(),
                "Updated organization settings", null);
        return org;
    }

    public List<Map<String, Object>> listMembers(UUID orgId, AuthenticatedUser user) {
        requireMembership(orgId, user);
        List<OrganizationMember> members = memberRepository.findByOrganizationId(orgId);
        List<Map<String, Object>> result = new ArrayList<>();
        for (OrganizationMember m : members) {
            User u = userRepository.findById(m.getUserId()).orElse(null);
            if (u != null) {
                result.add(Map.of(
                        "memberId", m.getId(),
                        "userId", u.getId(),
                        "email", u.getEmail(),
                        "fullName", u.getFullName(),
                        "role", m.getRole().name(),
                        "joinedAt", m.getJoinedAt()
                ));
            }
        }
        return result;
    }

    @Transactional
    public Map<String, Object> addMember(UUID orgId, AuthenticatedUser actor, String email, Role role) {
        requireRole(orgId, actor, Set.of(Role.ORGANIZATION_ADMIN));
        User target = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> ApiException.notFound("User with email not found: " + email));
        if (memberRepository.existsByOrganizationIdAndUserId(orgId, target.getId())) {
            throw ApiException.conflict("User is already a member of this organization");
        }
        OrganizationMember member = new OrganizationMember();
        member.setOrganizationId(orgId);
        member.setUserId(target.getId());
        member.setRole(role == null ? Role.DEVELOPER : role);
        member = memberRepository.save(member);
        auditService.record(orgId, actor.id(), actor.email(),
                "ORG_MEMBER_ADDED", "ORGANIZATION_MEMBER", member.getId().toString(),
                "Added " + email + " as " + member.getRole(), null);
        return Map.of(
                "memberId", member.getId(),
                "userId", target.getId(),
                "email", target.getEmail(),
                "fullName", target.getFullName(),
                "role", member.getRole().name(),
                "joinedAt", member.getJoinedAt()
        );
    }

    public List<AuditLog> getAuditLogs(UUID orgId, AuthenticatedUser user, int size) {
        requireMembership(orgId, user);
        return auditLogRepository.findByOrganizationIdOrderByCreatedAtDesc(
                orgId, PageRequest.of(0, Math.min(Math.max(size, 1), 100))).getContent();
    }
}
