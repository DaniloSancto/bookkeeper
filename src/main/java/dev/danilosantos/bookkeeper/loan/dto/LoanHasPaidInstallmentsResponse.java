package dev.danilosantos.bookkeeper.loan.dto;

import java.util.List;

/** 409 body: lets a client warn which paid installments' expenses would be removed before retrying with cascade. */
public record LoanHasPaidInstallmentsResponse(String message, Long loanId, List<Integer> paidInstallments) {
}
