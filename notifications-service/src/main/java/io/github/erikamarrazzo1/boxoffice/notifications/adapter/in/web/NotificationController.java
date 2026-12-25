package io.github.erikamarrazzo1.boxoffice.notifications.adapter.in.web;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.erikamarrazzo1.boxoffice.notifications.application.NotificationService;
import io.github.erikamarrazzo1.boxoffice.notifications.domain.Notification;

@RestController
class NotificationController {

    private final NotificationService notifications;

    NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping("/api/notifications")
    List<Notification> findByBooking(@RequestParam UUID bookingId, @AuthenticationPrincipal Jwt jwt) {
        return notifications.findByBooking(bookingId, jwt.getClaimAsString("email"),
                jwt.getClaimAsStringList("roles").contains("ADMIN"));
    }

}
