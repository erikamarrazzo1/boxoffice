package io.github.erikamarrazzo1.boxoffice.booking.application;

import java.time.Duration;
import java.util.UUID;

public interface SeatHolds {

    boolean tryHold(UUID seatId, UUID bookingId, Duration duration);

    void release(UUID seatId, UUID bookingId);

}
