package io.github.erikamarrazzo1.boxoffice.booking.application;

import java.time.Duration;
import java.util.UUID;

/** Short-lived exclusive holds on seats. */
public interface SeatHolds {

    /** @return {@code false} if another booking is holding the seat */
    boolean tryHold(UUID seatId, UUID bookingId, Duration duration);

    /** Does nothing if the seat is no longer held by this booking. */
    void release(UUID seatId, UUID bookingId);

}
