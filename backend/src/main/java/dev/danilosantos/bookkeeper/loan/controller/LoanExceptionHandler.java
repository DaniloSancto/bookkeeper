package dev.danilosantos.bookkeeper.loan.controller;

import dev.danilosantos.bookkeeper.common.error.ApiProblem;
import dev.danilosantos.bookkeeper.loan.exception.InstallmentAlreadyPaidException;
import dev.danilosantos.bookkeeper.loan.exception.InstallmentNotPaidException;
import dev.danilosantos.bookkeeper.loan.exception.InvalidInstallmentPaymentException;
import dev.danilosantos.bookkeeper.loan.exception.InvalidLoanException;
import dev.danilosantos.bookkeeper.loan.exception.LoanHasPaidInstallmentsException;
import dev.danilosantos.bookkeeper.loan.exception.LoanInstallmentNotFoundException;
import dev.danilosantos.bookkeeper.loan.exception.LoanNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class LoanExceptionHandler {

    @ExceptionHandler(LoanNotFoundException.class)
    public ProblemDetail handleLoanNotFound(LoanNotFoundException ex) {
        return ApiProblem.of(HttpStatus.NOT_FOUND, "LOAN_NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler(LoanInstallmentNotFoundException.class)
    public ProblemDetail handleInstallmentNotFound(LoanInstallmentNotFoundException ex) {
        return ApiProblem.of(HttpStatus.NOT_FOUND, "INSTALLMENT_NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler(InvalidLoanException.class)
    public ProblemDetail handleInvalidLoan(InvalidLoanException ex) {
        return ApiProblem.of(HttpStatus.BAD_REQUEST, "INVALID_LOAN", ex.getMessage());
    }

    @ExceptionHandler(InvalidInstallmentPaymentException.class)
    public ProblemDetail handleInvalidPayment(InvalidInstallmentPaymentException ex) {
        return ApiProblem.of(HttpStatus.BAD_REQUEST, "INVALID_INSTALLMENT_PAYMENT", ex.getMessage());
    }

    @ExceptionHandler(InstallmentAlreadyPaidException.class)
    public ProblemDetail handleAlreadyPaid(InstallmentAlreadyPaidException ex) {
        return ApiProblem.of(HttpStatus.CONFLICT, "INSTALLMENT_ALREADY_PAID", ex.getMessage());
    }

    @ExceptionHandler(InstallmentNotPaidException.class)
    public ProblemDetail handleNotPaid(InstallmentNotPaidException ex) {
        return ApiProblem.of(HttpStatus.CONFLICT, "INSTALLMENT_NOT_PAID", ex.getMessage());
    }

    /** Lets a client warn which paid installments' expenses would be removed before retrying with cascade. */
    @ExceptionHandler(LoanHasPaidInstallmentsException.class)
    public ProblemDetail handleHasPaidInstallments(LoanHasPaidInstallmentsException ex) {
        ProblemDetail problem = ApiProblem.of(HttpStatus.CONFLICT, "LOAN_HAS_PAID_INSTALLMENTS", ex.getMessage());
        problem.setProperty("loanId", ex.getLoanId());
        problem.setProperty("paidInstallments", ex.getPaidInstallments());
        return problem;
    }
}
