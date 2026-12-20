package io.github.erikamarrazzo1.boxoffice.events;

import java.time.Instant;
import java.util.UUID;

public record PaymentRequested(
        UUID eventId,
        Instant occurredAt,
        UUID bookingId,
        UUID paymentId) implements IntegrationEvent {
}
