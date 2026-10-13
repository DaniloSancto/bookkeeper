package dev.danilosantos.bookkeeper.loan.exception;

public class LoanInstallmentNotFoundException extends RuntimeException {

    public LoanInstallmentNotFoundException(Integer number) {
        super("Installment not found: " + number);
    }
}
