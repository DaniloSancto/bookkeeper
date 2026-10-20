package dev.danilosantos.bookkeeper.expense.dto;

import dev.danilosantos.bookkeeper.expense.entity.PaymentType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CreateExpenseRequest(BigDecimal amount, PaymentType paymentType, BigDecimal fees, String location,
                                   String description, LocalDateTime paidAt, Long categoryId) {
}
