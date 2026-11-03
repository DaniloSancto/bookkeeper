package dev.danilosantos.bookkeeper.statement.dto;

import dev.danilosantos.bookkeeper.statement.service.parser.Bank;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * What a statement PDF contains, before anything is saved. {@code reconciled} is false when the extracted lines
 * don't add up to the bank's own totals ({@code statementIn}/{@code statementOut}, null when not printed) —
 * then some line was missed or misread and the client should warn before importing.
 */
public record StatementPreviewResponse(Bank bank, LocalDate periodStart, LocalDate periodEnd, boolean reconciled,
                                       BigDecimal statementIn, BigDecimal statementOut, BigDecimal parsedIn,
                                       BigDecimal parsedOut, List<StatementLineResponse> lines) {
}
