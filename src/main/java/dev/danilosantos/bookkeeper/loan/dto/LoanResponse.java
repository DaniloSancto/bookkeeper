package dev.danilosantos.bookkeeper.loan.dto;

import dev.danilosantos.bookkeeper.loan.entity.Loan;
import dev.danilosantos.bookkeeper.loan.entity.LoanInstallment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Totals are sums of recorded values only: {@code remainingBalance} is the scheduled amount of the
 * unpaid installments (what the contract says is still owed, before any early-payment discount).
 */
public record LoanResponse(Long id, String lender, BigDecimal principal, BigDecimal monthlyRate,
                           Integer installmentsCount, LocalDate contractedOn, Long incomeId,
                           BigDecimal totalScheduled, BigDecimal totalPaid, BigDecimal interestSaved,
                           BigDecimal remainingBalance, List<LoanInstallmentResponse> installments) {

    public static LoanResponse from(Loan loan, Long incomeId, List<LoanInstallment> installments) {
        BigDecimal totalScheduled = sum(installments, i -> true, LoanInstallment::getScheduledAmount);
        BigDecimal paidScheduled = sum(installments, LoanInstallment::isPaid, LoanInstallment::getScheduledAmount);
        BigDecimal totalPaid = sum(installments, LoanInstallment::isPaid, LoanInstallment::getPaidAmount);

        return new LoanResponse(loan.getId(), loan.getLender(), loan.getPrincipal(), loan.getMonthlyRate(),
                loan.getInstallmentsCount(), loan.getContractedOn(), incomeId, totalScheduled, totalPaid,
                paidScheduled.subtract(totalPaid), totalScheduled.subtract(paidScheduled),
                installments.stream().map(LoanInstallmentResponse::from).toList());
    }

    private static BigDecimal sum(List<LoanInstallment> installments, Predicate<LoanInstallment> filter,
                                  Function<LoanInstallment, BigDecimal> value) {
        return installments.stream().filter(filter).map(value).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
