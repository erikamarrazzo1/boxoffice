package io.github.erikamarrazzo1.boxoffice.booking.application;

public class EmailAlreadyRegisteredException extends RuntimeException {

    public EmailAlreadyRegisteredException(String email) {
        super("Email %s is already registered".formatted(email));
    }

}
