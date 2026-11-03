package dev.danilosantos.bookkeeper.statement.service.parser;

import dev.danilosantos.bookkeeper.expense.entity.PaymentType;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One movement as the bank printed it.
 *
 * @param amount        always positive; {@code type} carries the direction
 * @param description   suggested description for the expense/income, editable by the user
 * @param counterparty  who received/sent the money, when the statement names them
 * @param paymentType   suggested for expenses only (Pix, debit card), else {@code null}
 * @param statementText the line's original text, used to recognize it again in a later import
 */
public record ParsedLine(LocalDate date, LineType type, BigDecimal amount, String description, String counterparty,
                         PaymentType paymentType, LineKind kind, String statementText) {
}
