package dev.danilosantos.bookkeeper.expense.dto;

import dev.danilosantos.bookkeeper.expense.entity.Expense;
import dev.danilosantos.bookkeeper.expense.entity.PaymentType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ExpenseResponse(Long id, BigDecimal amount, PaymentType paymentType, BigDecimal fees, String location,
                              String description, LocalDateTime paidAt, Long categoryId) {

    public static ExpenseResponse from(Expense expense) {
        return new ExpenseResponse(expense.getId(), expense.getAmount(), expense.getPaymentType(), expense.getFees(),
                expense.getLocation(), expense.getDescription(), expense.getPaidAt(), expense.getCategoryId());
    }
}
