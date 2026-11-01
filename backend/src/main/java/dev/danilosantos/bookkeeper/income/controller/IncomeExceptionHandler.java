package dev.danilosantos.bookkeeper.income.controller;

import dev.danilosantos.bookkeeper.common.error.ApiProblem;
import dev.danilosantos.bookkeeper.income.exception.IncomeLinkedToLoanException;
import dev.danilosantos.bookkeeper.income.exception.IncomeNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class IncomeExceptionHandler {

    @ExceptionHandler(IncomeNotFoundException.class)
    public ProblemDetail handleIncomeNotFound(IncomeNotFoundException ex) {
        return ApiProblem.of(HttpStatus.NOT_FOUND, "INCOME_NOT_FOUND", ex.getMessage());
    }

    /** Lets a client warn which loan would be deleted before retrying with cascade. */
    @ExceptionHandler(IncomeLinkedToLoanException.class)
    public ProblemDetail handleLinkedToLoan(IncomeLinkedToLoanException ex) {
        ProblemDetail problem = ApiProblem.of(HttpStatus.CONFLICT, "INCOME_LINKED_TO_LOAN", ex.getMessage());
        problem.setProperty("loanId", ex.getLoanId());
        return problem;
    }
}
