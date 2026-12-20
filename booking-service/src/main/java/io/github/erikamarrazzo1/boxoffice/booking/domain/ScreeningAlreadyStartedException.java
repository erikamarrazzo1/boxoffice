package io.github.erikamarrazzo1.boxoffice.booking.domain;

import java.util.UUID;

public class ScreeningAlreadyStartedException extends RuntimeException {

    public ScreeningAlreadyStartedException(UUID screeningId) {
        super("Screening %s has already started".formatted(screeningId));
    }

}
