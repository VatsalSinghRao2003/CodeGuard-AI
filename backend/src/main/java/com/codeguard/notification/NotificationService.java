package com.codeguard.notification;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class NotificationService {
    private final NotificationRepository repository;

    public NotificationService(NotificationRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void notifyUser(UUID userId, UUID orgId, String title, String message, String type, String link) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setOrganizationId(orgId);
        n.setTitle(title);
        n.setMessage(message);
        n.setType(type);
        n.setLink(link);
        repository.save(n);
    }

    public List<Notification> listForUser(UUID userId) {
        return repository.findTop30ByUserIdOrderByCreatedAtDesc(userId);
    }

    public long unreadCount(UUID userId) {
        return repository.countByUserIdAndReadFlagFalse(userId);
    }

    @Transactional
    public void markRead(UUID userId, UUID notificationId) {
        repository.findById(notificationId).ifPresent(n -> {
            if (n.getUserId().equals(userId)) {
                n.setReadFlag(true);
                repository.save(n);
            }
        });
    }
}
