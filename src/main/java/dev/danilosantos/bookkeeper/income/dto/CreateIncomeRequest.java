package dev.danilosantos.bookkeeper.income.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CreateIncomeRequest(BigDecimal amount, String source, LocalDate receivedOn, Long categoryId) {
}
