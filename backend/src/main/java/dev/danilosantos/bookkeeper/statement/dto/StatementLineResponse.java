package dev.danilosantos.bookkeeper.statement.dto;

import dev.danilosantos.bookkeeper.expense.entity.PaymentType;
import dev.danilosantos.bookkeeper.statement.service.parser.LineKind;
import dev.danilosantos.bookkeeper.statement.service.parser.LineType;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One extracted line. {@code fingerprint} identifies it across overlapping statements and must be echoed back on
 * import; {@code duplicate} means it was already imported and its record still exists.
 */
public record StatementLineResponse(String fingerprint, LocalDate date, LineType type, BigDecimal amount,
                                    String description, String counterparty, PaymentType paymentType,
                                    LineKind kind, boolean duplicate) {
}
