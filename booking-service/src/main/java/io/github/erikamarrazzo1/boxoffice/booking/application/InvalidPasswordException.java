package io.github.erikamarrazzo1.boxoffice.booking.application;

public class InvalidPasswordException extends RuntimeException {

    public InvalidPasswordException(String message) {
        super(message);
    }

}
