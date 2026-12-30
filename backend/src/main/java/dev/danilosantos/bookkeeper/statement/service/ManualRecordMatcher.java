package dev.danilosantos.bookkeeper.statement.service;

import dev.danilosantos.bookkeeper.statement.repository.ManualRecord;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Tells which statement lines the user seems to have recorded by hand: same amount, dates close enough for a
 * weekend or a late posting. Each record explains a single line, so a second equal purchase isn't hidden.
 */
public final class ManualRecordMatcher {

    public static final int DAYS_APART = 3;

    private final List<ManualRecord> unmatched;

    public ManualRecordMatcher(List<ManualRecord> records) {
        this.unmatched = new ArrayList<>(records);
    }

    public boolean match(LocalDate date, BigDecimal amount) {
        Optional<ManualRecord> closest = unmatched.stream()
                .filter(record -> record.amount().compareTo(amount) == 0 && daysApart(record, date) <= DAYS_APART)
                .min(Comparator.comparingLong(record -> daysApart(record, date)));
        closest.ifPresent(unmatched::remove);
        return closest.isPresent();
    }

    private static long daysApart(ManualRecord record, LocalDate date) {
        return Math.abs(ChronoUnit.DAYS.between(record.date(), date));
    }
}
