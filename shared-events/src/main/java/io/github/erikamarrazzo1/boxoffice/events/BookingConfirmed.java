package io.github.erikamarrazzo1.boxoffice.events;

import java.time.Instant;
import java.util.UUID;

/** The booking is paid and the seat is taken. Carries what is needed to notify the customer. */
public record BookingConfirmed(
        UUID eventId,
        Instant occurredAt,
        UUID bookingId,
        String customerEmail,
        String movie,
        String room,
        Instant startsAt,
        int seatRow,
        int seatNumber) implements IntegrationEvent {
}
