package dev.danilosantos.bookkeeper.income.dto;

import dev.danilosantos.bookkeeper.income.entity.Income;

import java.math.BigDecimal;
import java.time.LocalDate;

/** {@code loanId} is set when this is money received from a loan rather than real income. */
public record IncomeResponse(Long id, BigDecimal amount, String source, LocalDate receivedOn, Long categoryId,
                             Long loanId) {

    public static IncomeResponse from(Income income) {
        return new IncomeResponse(income.getId(), income.getAmount(), income.getSource(), income.getReceivedOn(),
                income.getCategoryId(), income.getLoanId());
    }
}
