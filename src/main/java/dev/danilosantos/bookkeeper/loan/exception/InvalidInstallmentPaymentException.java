package dev.danilosantos.bookkeeper.loan.exception;

public class InvalidInstallmentPaymentException extends RuntimeException {

    public InvalidInstallmentPaymentException(String message) {
        super(message);
    }
}
