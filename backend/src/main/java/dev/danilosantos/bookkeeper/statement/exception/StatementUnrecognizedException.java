package dev.danilosantos.bookkeeper.statement.exception;

/** No parser knows the layout — another bank/document type, or a scanned image with no text at all. */
public class StatementUnrecognizedException extends RuntimeException {

    public StatementUnrecognizedException(String message) {
        super(message);
    }
}
