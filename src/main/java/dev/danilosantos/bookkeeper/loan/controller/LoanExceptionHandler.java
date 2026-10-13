package dev.danilosantos.bookkeeper.loan.controller;

import dev.danilosantos.bookkeeper.loan.dto.LoanHasPaidInstallmentsResponse;
import dev.danilosantos.bookkeeper.loan.exception.InstallmentAlreadyPaidException;
import dev.danilosantos.bookkeeper.loan.exception.InstallmentNotPaidException;
import dev.danilosantos.bookkeeper.loan.exception.InvalidInstallmentPaymentException;
import dev.danilosantos.bookkeeper.loan.exception.InvalidLoanException;
import dev.danilosantos.bookkeeper.loan.exception.LoanHasPaidInstallmentsException;
import dev.danilosantos.bookkeeper.loan.exception.LoanInstallmentNotFoundException;
import dev.danilosantos.bookkeeper.loan.exception.LoanNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class LoanExceptionHandler {

    @ExceptionHandler({LoanNotFoundException.class, LoanInstallmentNotFoundException.class})
    public ResponseEntity<String> handleNotFound(RuntimeException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }

    @ExceptionHandler({InvalidLoanException.class, InvalidInstallmentPaymentException.class})
    public ResponseEntity<String> handleInvalid(RuntimeException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ex.getMessage());
    }

    @ExceptionHandler({InstallmentAlreadyPaidException.class, InstallmentNotPaidException.class})
    public ResponseEntity<String> handleConflict(RuntimeException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ex.getMessage());
    }

    @ExceptionHandler(LoanHasPaidInstallmentsException.class)
    public ResponseEntity<LoanHasPaidInstallmentsResponse> handleHasPaidInstallments(
            LoanHasPaidInstallmentsException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new LoanHasPaidInstallmentsResponse(ex.getMessage(), ex.getLoanId(), ex.getPaidInstallments()));
    }
}
