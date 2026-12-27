package dev.danilosantos.bookkeeper.statement.dto;

import dev.danilosantos.bookkeeper.expense.entity.PaymentType;
import dev.danilosantos.bookkeeper.statement.service.parser.LineType;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A previewed line the user confirmed, with their edits; {@code paymentType} only applies to expenses and
 * {@code merchantKey} is echoed back from the preview.
 */
public record ImportStatementLineRequest(String fingerprint, LineType type, LocalDate date, BigDecimal amount,
                                         String description, PaymentType paymentType, Long categoryId,
                                         String merchantKey) {
}
