package io.github.erikamarrazzo1.boxoffice.notifications.domain;

import java.time.Instant;
import java.util.UUID;

public record Notification(UUID eventId, UUID bookingId, String recipient, String subject, String body, Instant sentAt) {
}
