package dev.danilosantos.bookkeeper.loan.exception;

public class InstallmentNotPaidException extends RuntimeException {

    public InstallmentNotPaidException(Integer number) {
        super("Installment " + number + " is not paid");
    }
}
