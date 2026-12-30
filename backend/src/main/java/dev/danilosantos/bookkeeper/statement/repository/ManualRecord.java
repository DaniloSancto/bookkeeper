package dev.danilosantos.bookkeeper.statement.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** An expense or income that didn't come from a statement: typed in by the user or created by a loan. */
public record ManualRecord(BigDecimal amount, LocalDate date) {

    public ManualRecord(BigDecimal amount, LocalDateTime dateTime) {
        this(amount, dateTime.toLocalDate());
    }
}
