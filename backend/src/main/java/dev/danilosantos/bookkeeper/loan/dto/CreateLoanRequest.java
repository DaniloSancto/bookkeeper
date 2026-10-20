package dev.danilosantos.bookkeeper.loan.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * {@code installments} is the bank's table, in order. When omitted, a Price table is generated from
 * {@code monthlyRate} + {@code installmentsCount} as an approximation.
 */
public record CreateLoanRequest(String lender, BigDecimal principal, BigDecimal monthlyRate, Integer installmentsCount,
                                LocalDate contractedOn, List<InstallmentRequest> installments) {
}
