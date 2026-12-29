package com.codeguard.github;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface WebhookEventRepository extends JpaRepository<WebhookEvent, UUID> {
    Optional<WebhookEvent> findByDeliveryId(String deliveryId);
    boolean existsByDeliveryId(String deliveryId);
}
