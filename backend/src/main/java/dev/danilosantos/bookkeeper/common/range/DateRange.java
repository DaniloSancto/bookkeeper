package dev.danilosantos.bookkeeper.common.range;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A closed period of calendar days ({@code ?from=2026-10-01&to=2026-10-31} = all of October). For
 * {@code LocalDateTime} columns use {@link #startInclusive()}/{@link #endExclusive()}, so the last day is
 * covered up to its final instant without a 23:59:59.999... that the database could round into the next day.
 */
public record DateRange(LocalDate from, LocalDate to) {

    public DateRange {
        if (from == null || to == null) {
            throw new InvalidDateRangeException("Both 'from' and 'to' are required to filter by period");
        }
        if (from.isAfter(to)) {
            throw new InvalidDateRangeException("'from' (" + from + ") must not be after 'to' (" + to + ")");
        }
    }

    public static DateRange of(LocalDate from, LocalDate to) {
        return new DateRange(from, to);
    }

    public LocalDateTime startInclusive() {
        return from.atStartOfDay();
    }

    public LocalDateTime endExclusive() {
        return to.plusDays(1).atStartOfDay();
    }
}
