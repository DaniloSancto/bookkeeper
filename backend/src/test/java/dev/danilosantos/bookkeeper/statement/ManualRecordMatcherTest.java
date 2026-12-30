package dev.danilosantos.bookkeeper.statement;

import dev.danilosantos.bookkeeper.statement.repository.ManualRecord;
import dev.danilosantos.bookkeeper.statement.service.ManualRecordMatcher;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ManualRecordMatcherTest {

    private static final LocalDate DAY = LocalDate.of(2026, 9, 10);

    private static ManualRecord record(String amount, LocalDate date) {
        return new ManualRecord(new BigDecimal(amount), date);
    }

    @Test
    void matchesTheSameAmountUpToThreeDaysApart() {
        assertThat(new ManualRecordMatcher(List.of(record("10.0", DAY.minusDays(3)))).match(DAY, new BigDecimal("10.00")))
                .isTrue();
        assertThat(new ManualRecordMatcher(List.of(record("10.00", DAY.plusDays(4)))).match(DAY, new BigDecimal("10.00")))
                .isFalse();
        assertThat(new ManualRecordMatcher(List.of(record("10.01", DAY))).match(DAY, new BigDecimal("10.00"))).isFalse();
    }

    @Test
    void eachRecordExplainsOnlyOneLine() {
        ManualRecordMatcher matcher = new ManualRecordMatcher(List.of(record("10.00", DAY)));

        assertThat(matcher.match(DAY, new BigDecimal("10.00"))).isTrue();
        assertThat(matcher.match(DAY, new BigDecimal("10.00"))).isFalse();
    }

    @Test
    void takesTheClosestRecordSoTheOtherStillMatchesItsOwnLine() {
        ManualRecordMatcher matcher =
                new ManualRecordMatcher(List.of(record("10.00", DAY.plusDays(3)), record("10.00", DAY)));

        assertThat(matcher.match(DAY, new BigDecimal("10.00"))).isTrue();
        assertThat(matcher.match(DAY.plusDays(5), new BigDecimal("10.00"))).isTrue();
    }
}
