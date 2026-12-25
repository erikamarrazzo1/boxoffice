package io.github.erikamarrazzo1.boxoffice.booking.application;

public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Invalid email or password");
    }

}
