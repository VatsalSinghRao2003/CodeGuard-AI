package com.codeguard.qualitygate;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QualityPolicyRepository extends JpaRepository<QualityPolicy, UUID> {
    Optional<QualityPolicy> findFirstByOrganizationIdAndActiveTrueOrderByVersionDesc(UUID organizationId);
    List<QualityPolicy> findByOrganizationIdOrderByVersionDesc(UUID organizationId);
}
