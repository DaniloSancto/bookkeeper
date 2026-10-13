package dev.danilosantos.bookkeeper.expense.dto;

/** 409 body: lets a client warn which loan installment would be reopened before retrying with cascade. */
public record ExpenseLinkedToLoanResponse(String message, Long loanId, Integer installmentNumber) {
}
