package io.github.erikamarrazzo1.boxoffice.events;

import java.time.Instant;
import java.util.UUID;

/** The provider confirmed the payment of a booking. */
public record PaymentSucceeded(
        UUID eventId,
        Instant occurredAt,
        UUID bookingId,
        UUID paymentId) implements IntegrationEvent {
}
