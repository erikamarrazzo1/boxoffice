package io.github.erikamarrazzo1.boxoffice.booking.application;

import java.util.UUID;

public class NotFoundException extends RuntimeException {

    public NotFoundException(String what, UUID id) {
        super("%s %s not found".formatted(what, id));
    }

}
