package dev.danilosantos.bookkeeper.statement.service.parser;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * @param statementIn  total money in as printed by the bank, or {@code null} if the statement doesn't say
 * @param statementOut total money out as printed by the bank, or {@code null} if the statement doesn't say
 */
public record ParsedStatement(Bank bank, LocalDate periodStart, LocalDate periodEnd, List<ParsedLine> lines,
                              BigDecimal statementIn, BigDecimal statementOut) {

    public BigDecimal parsedIn() {
        return sum(LineType.INCOME);
    }

    public BigDecimal parsedOut() {
        return sum(LineType.EXPENSE);
    }

    /** True when the extracted lines add up to the bank's own totals, i.e. nothing was missed or read twice. */
    public boolean reconciled() {
        return statementIn != null && statementOut != null
                && statementIn.compareTo(parsedIn()) == 0 && statementOut.compareTo(parsedOut()) == 0;
    }

    private BigDecimal sum(LineType type) {
        return lines.stream()
                .filter(line -> line.type() == type)
                .map(ParsedLine::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
