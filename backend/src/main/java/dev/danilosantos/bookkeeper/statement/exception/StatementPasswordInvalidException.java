package dev.danilosantos.bookkeeper.statement.exception;

public class StatementPasswordInvalidException extends RuntimeException {

    public StatementPasswordInvalidException() {
        super("The password does not open this statement PDF");
    }
}
