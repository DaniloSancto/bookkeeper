package dev.danilosantos.bookkeeper.loan.exception;

public class InstallmentAlreadyPaidException extends RuntimeException {

    public InstallmentAlreadyPaidException(Integer number) {
        super("Installment " + number + " is already paid");
    }
}
