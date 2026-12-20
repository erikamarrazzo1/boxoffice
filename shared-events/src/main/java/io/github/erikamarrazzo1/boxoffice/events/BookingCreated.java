package io.github.erikamarrazzo1.boxoffice.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record BookingCreated(
        UUID eventId,
        Instant occurredAt,
        UUID bookingId,
        BigDecimal amount,
        String currency,
        Instant holdExpiresAt) implements IntegrationEvent {
}
