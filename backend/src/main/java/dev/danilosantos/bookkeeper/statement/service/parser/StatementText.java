package dev.danilosantos.bookkeeper.statement.service.parser;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Text helpers shared by the parsers. */
public final class StatementText {

    /** Santander cuts counterparty names at 25 characters; a shorter match could be a different person. */
    private static final int MIN_TRUNCATED_NAME = 20;

    private StatementText() {
    }

    /** Non-blank lines with runs of whitespace collapsed — extraction spacing varies, the words don't. */
    public static List<String> lines(String text) {
        return Arrays.stream(text.split("\\R"))
                .map(line -> line.replaceAll("\\s+", " ").trim())
                .filter(line -> !line.isEmpty())
                .toList();
    }

    /** {@code "1.239,22"} → {@code 1239.22}. */
    public static BigDecimal amount(String brazilian) {
        return new BigDecimal(brazilian.replace(".", "").replace(',', '.')).setScale(2, RoundingMode.UNNECESSARY);
    }

    /** Bills print only day and month: a month after the closing month belongs to the previous year. */
    static LocalDate dateUpTo(LocalDate closing, int day, int month) {
        return LocalDate.of(month > closing.getMonthValue() ? closing.getYear() - 1 : closing.getYear(), month, day);
    }

    /** Upper case, no accents, single spaces: how two spellings of the same text are compared. */
    public static String normalize(String text) {
        String withoutAccents = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return withoutAccents.replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
    }

    /** Whether {@code counterparty} is the account holder, allowing for the bank truncating long names. */
    public static boolean isHolder(String holder, String counterparty) {
        if (holder == null || counterparty == null) {
            return false;
        }
        String h = normalize(holder);
        String c = normalize(counterparty);
        return h.equals(c) || (c.length() >= MIN_TRUNCATED_NAME && h.length() > c.length() && h.startsWith(c));
    }
}
