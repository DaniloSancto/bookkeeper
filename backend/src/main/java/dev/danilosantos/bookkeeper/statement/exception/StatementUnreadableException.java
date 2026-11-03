package dev.danilosantos.bookkeeper.statement.exception;

public class StatementUnreadableException extends RuntimeException {

    public StatementUnreadableException() {
        super("The file is not a readable PDF");
    }
}
