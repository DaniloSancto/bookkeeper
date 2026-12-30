package dev.danilosantos.bookkeeper.user.controller;

import dev.danilosantos.bookkeeper.common.error.ApiProblem;
import dev.danilosantos.bookkeeper.user.exception.EmailAlreadyInUseException;
import dev.danilosantos.bookkeeper.user.exception.RegistrationClosedException;
import dev.danilosantos.bookkeeper.user.exception.UserNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class UserExceptionHandler {

    @ExceptionHandler(UserNotFoundException.class)
    public ProblemDetail handleUserNotFound(UserNotFoundException ex) {
        return ApiProblem.of(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler(EmailAlreadyInUseException.class)
    public ProblemDetail handleEmailAlreadyInUse(EmailAlreadyInUseException ex) {
        return ApiProblem.of(HttpStatus.CONFLICT, "EMAIL_IN_USE", ex.getMessage());
    }

    @ExceptionHandler(RegistrationClosedException.class)
    public ProblemDetail handleRegistrationClosed(RegistrationClosedException ex) {
        return ApiProblem.of(HttpStatus.FORBIDDEN, "REGISTRATION_CLOSED", ex.getMessage());
    }
}
