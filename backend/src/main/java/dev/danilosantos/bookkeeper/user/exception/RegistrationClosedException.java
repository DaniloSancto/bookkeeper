package dev.danilosantos.bookkeeper.user.exception;

public class RegistrationClosedException extends RuntimeException {

    public RegistrationClosedException() {
        super("Registration is closed");
    }
}
