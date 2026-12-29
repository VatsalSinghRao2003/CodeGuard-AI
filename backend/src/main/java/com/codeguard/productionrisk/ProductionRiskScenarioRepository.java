package com.codeguard.productionrisk;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ProductionRiskScenarioRepository extends JpaRepository<ProductionRiskScenario, UUID> {
    List<ProductionRiskScenario> findByReviewId(UUID reviewId);
    List<ProductionRiskScenario> findByReviewIdOrderBySeverityAsc(UUID reviewId);
    void deleteByReviewId(UUID reviewId);
}
