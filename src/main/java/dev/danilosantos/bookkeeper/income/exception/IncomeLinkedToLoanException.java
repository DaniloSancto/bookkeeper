package dev.danilosantos.bookkeeper.income.exception;

/** The income is the money received from a loan, so changing it must go through the loan. */
public class IncomeLinkedToLoanException extends RuntimeException {

    private final Long loanId;

    public IncomeLinkedToLoanException(String message, Long loanId) {
        super(message);
        this.loanId = loanId;
    }

    public Long getLoanId() {
        return loanId;
    }
}
