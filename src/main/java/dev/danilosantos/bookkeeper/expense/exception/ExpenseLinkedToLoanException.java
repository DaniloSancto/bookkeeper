package dev.danilosantos.bookkeeper.expense.exception;

/** The expense records the payment of a loan installment, so changing it must go through the loan. */
public class ExpenseLinkedToLoanException extends RuntimeException {

    private final Long loanId;
    private final Integer installmentNumber;

    public ExpenseLinkedToLoanException(String message, Long loanId, Integer installmentNumber) {
        super(message);
        this.loanId = loanId;
        this.installmentNumber = installmentNumber;
    }

    public Long getLoanId() {
        return loanId;
    }

    public Integer getInstallmentNumber() {
        return installmentNumber;
    }
}
