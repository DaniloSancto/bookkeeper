package dev.danilosantos.bookkeeper.loan.dto;

import dev.danilosantos.bookkeeper.expense.entity.PaymentType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PayInstallmentRequest(BigDecimal amount, LocalDateTime paidAt, PaymentType paymentType) {
}
