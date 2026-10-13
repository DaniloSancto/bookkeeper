package dev.danilosantos.bookkeeper.loan.dto;

import dev.danilosantos.bookkeeper.loan.entity.LoanInstallment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** {@code interestSaved} = scheduled − paid; null while unpaid. */
public record LoanInstallmentResponse(Integer number, LocalDate dueOn, BigDecimal scheduledAmount,
                                      BigDecimal paidAmount, LocalDateTime paidAt, BigDecimal interestSaved,
                                      Long expenseId) {

    public static LoanInstallmentResponse from(LoanInstallment installment) {
        BigDecimal interestSaved = installment.isPaid()
                ? installment.getScheduledAmount().subtract(installment.getPaidAmount())
                : null;
        return new LoanInstallmentResponse(installment.getNumber(), installment.getDueOn(),
                installment.getScheduledAmount(), installment.getPaidAmount(), installment.getPaidAt(),
                interestSaved, installment.getExpenseId());
    }
}
