package dev.danilosantos.bookkeeper.expense.controller;

import dev.danilosantos.bookkeeper.expense.dto.ExpenseLinkedToLoanResponse;
import dev.danilosantos.bookkeeper.expense.exception.ExpenseLinkedToLoanException;
import dev.danilosantos.bookkeeper.expense.exception.ExpenseNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ExpenseExceptionHandler {

    @ExceptionHandler(ExpenseNotFoundException.class)
    public ResponseEntity<String> handleExpenseNotFound(ExpenseNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }

    @ExceptionHandler(ExpenseLinkedToLoanException.class)
    public ResponseEntity<ExpenseLinkedToLoanResponse> handleLinkedToLoan(ExpenseLinkedToLoanException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ExpenseLinkedToLoanResponse(ex.getMessage(), ex.getLoanId(), ex.getInstallmentNumber()));
    }
}
