package dev.danilosantos.bookkeeper.loan.exception;

import java.util.List;

/** Deleting this loan would also remove the expenses of these paid installments; needs explicit cascade. */
public class LoanHasPaidInstallmentsException extends RuntimeException {

    private final Long loanId;
    private final List<Integer> paidInstallments;

    public LoanHasPaidInstallmentsException(Long loanId, List<Integer> paidInstallments) {
        super("Loan " + loanId + " has paid installments whose expenses would be removed: " + paidInstallments);
        this.loanId = loanId;
        this.paidInstallments = paidInstallments;
    }

    public Long getLoanId() {
        return loanId;
    }

    public List<Integer> getPaidInstallments() {
        return paidInstallments;
    }
}
