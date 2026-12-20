package io.github.erikamarrazzo1.boxoffice.events;

import java.time.Instant;
import java.util.UUID;

public record RefundRequested(
        UUID eventId,
        Instant occurredAt,
        UUID bookingId,
        UUID paymentId,
        String customerEmail,
        String movie,
        Instant startsAt) implements IntegrationEvent {
}
