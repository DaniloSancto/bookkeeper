package dev.danilosantos.bookkeeper.loan.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record InstallmentRequest(LocalDate dueOn, BigDecimal amount) {
}
