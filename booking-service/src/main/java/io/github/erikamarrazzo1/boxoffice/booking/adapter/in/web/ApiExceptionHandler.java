package io.github.erikamarrazzo1.boxoffice.booking.adapter.in.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import io.github.erikamarrazzo1.boxoffice.booking.application.EmailAlreadyRegisteredException;
import io.github.erikamarrazzo1.boxoffice.booking.application.InvalidCredentialsException;
import io.github.erikamarrazzo1.boxoffice.booking.application.InvalidPasswordException;
import io.github.erikamarrazzo1.boxoffice.booking.application.NotFoundException;
import io.github.erikamarrazzo1.boxoffice.booking.domain.ScreeningAlreadyStartedException;
import io.github.erikamarrazzo1.boxoffice.booking.domain.SeatUnavailableException;

@RestControllerAdvice
class ApiExceptionHandler {

    @ExceptionHandler
    ProblemDetail notFound(NotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler
    ProblemDetail invalidPassword(InvalidPasswordException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler
    ProblemDetail invalidCredentials(InvalidCredentialsException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, ex.getMessage());
    }

    @ExceptionHandler({ SeatUnavailableException.class, EmailAlreadyRegisteredException.class, ScreeningAlreadyStartedException.class })
    ProblemDetail conflict(RuntimeException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }

}
