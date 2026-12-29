package com.codeguard.audit;

import com.codeguard.common.SecretRedactor;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AuditService {
    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void record(UUID organizationId, UUID userId, String userEmail,
                       String action, String resourceType, String resourceId,
                       String details, String ipAddress) {
        AuditLog log = new AuditLog();
        log.setOrganizationId(organizationId);
        log.setUserId(userId);
        log.setUserEmail(userEmail);
        log.setAction(action);
        log.setResourceType(resourceType);
        log.setResourceId(resourceId);
        log.setDetails(SecretRedactor.redact(details));
        log.setIpAddress(ipAddress);
        log.setCorrelationId(MDC.get("correlationId"));
        repository.save(log);
    }
}
