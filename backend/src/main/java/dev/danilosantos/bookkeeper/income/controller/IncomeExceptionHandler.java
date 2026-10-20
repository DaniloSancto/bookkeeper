package dev.danilosantos.bookkeeper.income.controller;

import dev.danilosantos.bookkeeper.income.dto.IncomeLinkedToLoanResponse;
import dev.danilosantos.bookkeeper.income.exception.IncomeLinkedToLoanException;
import dev.danilosantos.bookkeeper.income.exception.IncomeNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class IncomeExceptionHandler {

    @ExceptionHandler(IncomeNotFoundException.class)
    public ResponseEntity<String> handleIncomeNotFound(IncomeNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }

    @ExceptionHandler(IncomeLinkedToLoanException.class)
    public ResponseEntity<IncomeLinkedToLoanResponse> handleLinkedToLoan(IncomeLinkedToLoanException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new IncomeLinkedToLoanResponse(ex.getMessage(), ex.getLoanId()));
    }
}
