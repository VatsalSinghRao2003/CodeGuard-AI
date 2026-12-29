package com.codeguard.notification;

import com.codeguard.auth.AuthenticatedUser;
import com.codeguard.common.ApiResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public Map<String, Object> list(@AuthenticationPrincipal AuthenticatedUser user) {
        List<Notification> items = notificationService.listForUser(user.id());
        return Map.of(
                "items", items,
                "unreadCount", notificationService.unreadCount(user.id())
        );
    }

    @PostMapping("/{id}/read")
    public ApiResponse.MessageResponse markRead(@AuthenticationPrincipal AuthenticatedUser user,
                                                @PathVariable UUID id) {
        notificationService.markRead(user.id(), id);
        return new ApiResponse.MessageResponse("Notification marked as read");
    }
}
