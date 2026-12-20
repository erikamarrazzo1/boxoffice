package io.github.erikamarrazzo1.boxoffice.events;

import java.time.Instant;
import java.util.UUID;

public record BookingCancelled(
        UUID eventId,
        Instant occurredAt,
        UUID bookingId,
        String customerEmail,
        String movie,
        Instant startsAt) implements IntegrationEvent {
}
