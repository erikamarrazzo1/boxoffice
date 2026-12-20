package io.github.erikamarrazzo1.boxoffice.booking.domain;

import java.time.Instant;
import java.util.UUID;

public record Screening(UUID id, String movie, String room, Instant startsAt, Money price) {

    public boolean hasStartedAt(Instant instant) {
        return !instant.isBefore(startsAt);
    }

}
