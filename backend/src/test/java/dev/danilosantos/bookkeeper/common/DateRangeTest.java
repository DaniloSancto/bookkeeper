package dev.danilosantos.bookkeeper.common;

import dev.danilosantos.bookkeeper.common.range.DateRange;
import dev.danilosantos.bookkeeper.common.range.InvalidDateRangeException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DateRangeTest {

    private static final LocalDate OCT_1 = LocalDate.of(2026, 10, 1);
    private static final LocalDate OCT_31 = LocalDate.of(2026, 10, 31);

    @Test
    void bothDatesAreInclusiveSoTheExclusiveEndIsTheNextMidnight() {
        DateRange range = DateRange.of(OCT_1, OCT_31);

        assertThat(range.startInclusive()).isEqualTo(LocalDateTime.of(2026, 10, 1, 0, 0));
        assertThat(range.endExclusive()).isEqualTo(LocalDateTime.of(2026, 11, 1, 0, 0));
    }

    @Test
    void singleDayRangeIsAllowed() {
        assertThat(DateRange.of(OCT_1, OCT_1).to()).isEqualTo(OCT_1);
    }

    @Test
    void rejectsHalfOpenRange() {
        assertThatThrownBy(() -> DateRange.of(OCT_1, null)).isInstanceOf(InvalidDateRangeException.class);
        assertThatThrownBy(() -> DateRange.of(null, OCT_31)).isInstanceOf(InvalidDateRangeException.class);
    }

    @Test
    void rejectsFromAfterTo() {
        assertThatThrownBy(() -> DateRange.of(OCT_31, OCT_1)).isInstanceOf(InvalidDateRangeException.class);
    }
}
