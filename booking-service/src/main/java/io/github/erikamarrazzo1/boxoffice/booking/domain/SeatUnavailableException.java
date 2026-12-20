package io.github.erikamarrazzo1.boxoffice.booking.domain;

import java.util.UUID;

public class SeatUnavailableException extends RuntimeException {

    public SeatUnavailableException(UUID seatId) {
        super("Seat %s is not available".formatted(seatId));
    }

}
