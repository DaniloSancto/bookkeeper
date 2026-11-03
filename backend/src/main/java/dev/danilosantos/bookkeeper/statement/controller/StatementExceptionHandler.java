package dev.danilosantos.bookkeeper.statement.controller;

import dev.danilosantos.bookkeeper.common.error.ApiProblem;
import dev.danilosantos.bookkeeper.statement.exception.InvalidStatementImportException;
import dev.danilosantos.bookkeeper.statement.exception.StatementPasswordInvalidException;
import dev.danilosantos.bookkeeper.statement.exception.StatementPasswordRequiredException;
import dev.danilosantos.bookkeeper.statement.exception.StatementUnreadableException;
import dev.danilosantos.bookkeeper.statement.exception.StatementUnrecognizedException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** The upload itself was well-formed, so problems with the PDF's content are 422. */
@RestControllerAdvice
public class StatementExceptionHandler {

    /** The client should ask the user for the PDF's password and retry. */
    @ExceptionHandler(StatementPasswordRequiredException.class)
    public ProblemDetail handlePasswordRequired(StatementPasswordRequiredException ex) {
        return ApiProblem.of(HttpStatus.UNPROCESSABLE_CONTENT, "STATEMENT_PASSWORD_REQUIRED", ex.getMessage());
    }

    @ExceptionHandler(StatementPasswordInvalidException.class)
    public ProblemDetail handlePasswordInvalid(StatementPasswordInvalidException ex) {
        return ApiProblem.of(HttpStatus.UNPROCESSABLE_CONTENT, "STATEMENT_PASSWORD_INVALID", ex.getMessage());
    }

    @ExceptionHandler(StatementUnrecognizedException.class)
    public ProblemDetail handleUnrecognized(StatementUnrecognizedException ex) {
        return ApiProblem.of(HttpStatus.UNPROCESSABLE_CONTENT, "STATEMENT_UNRECOGNIZED", ex.getMessage());
    }

    @ExceptionHandler(StatementUnreadableException.class)
    public ProblemDetail handleUnreadable(StatementUnreadableException ex) {
        return ApiProblem.of(HttpStatus.UNPROCESSABLE_CONTENT, "STATEMENT_UNREADABLE", ex.getMessage());
    }

    @ExceptionHandler(InvalidStatementImportException.class)
    public ProblemDetail handleInvalidImport(InvalidStatementImportException ex) {
        return ApiProblem.of(HttpStatus.BAD_REQUEST, "STATEMENT_IMPORT_INVALID", ex.getMessage());
    }
}
