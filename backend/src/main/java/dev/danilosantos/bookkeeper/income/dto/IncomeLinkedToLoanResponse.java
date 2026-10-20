package dev.danilosantos.bookkeeper.income.dto;

/** 409 body: lets a client warn which loan would be deleted before retrying with cascade. */
public record IncomeLinkedToLoanResponse(String message, Long loanId) {
}
