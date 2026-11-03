package dev.danilosantos.bookkeeper.statement.exception;

public class StatementPasswordRequiredException extends RuntimeException {

    public StatementPasswordRequiredException() {
        super("The statement PDF is password-protected; send its password");
    }
}
