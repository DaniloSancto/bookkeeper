package dev.danilosantos.bookkeeper.expense.controller;

import dev.danilosantos.bookkeeper.common.error.ApiProblem;
import dev.danilosantos.bookkeeper.expense.exception.ExpenseLinkedToLoanException;
import dev.danilosantos.bookkeeper.expense.exception.ExpenseNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ExpenseExceptionHandler {

    @ExceptionHandler(ExpenseNotFoundException.class)
    public ProblemDetail handleExpenseNotFound(ExpenseNotFoundException ex) {
        return ApiProblem.of(HttpStatus.NOT_FOUND, "EXPENSE_NOT_FOUND", ex.getMessage());
    }

    /** Lets a client warn which loan installment would be reopened before retrying with cascade. */
    @ExceptionHandler(ExpenseLinkedToLoanException.class)
    public ProblemDetail handleLinkedToLoan(ExpenseLinkedToLoanException ex) {
        ProblemDetail problem = ApiProblem.of(HttpStatus.CONFLICT, "EXPENSE_LINKED_TO_LOAN", ex.getMessage());
        problem.setProperty("loanId", ex.getLoanId());
        problem.setProperty("installmentNumber", ex.getInstallmentNumber());
        return problem;
    }
}
