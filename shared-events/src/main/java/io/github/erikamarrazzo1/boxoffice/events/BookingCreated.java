package io.github.erikamarrazzo1.boxoffice.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** A seat is held for a customer until {@code holdExpiresAt}, waiting for the payment. */
public record BookingCreated(
        UUID eventId,
        Instant occurredAt,
        UUID bookingId,
        BigDecimal amount,
        String currency,
        Instant holdExpiresAt) implements IntegrationEvent {
}
