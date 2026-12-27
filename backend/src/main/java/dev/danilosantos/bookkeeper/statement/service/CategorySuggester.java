package dev.danilosantos.bookkeeper.statement.service;

import dev.danilosantos.bookkeeper.statement.repository.CategorizedRecord;
import dev.danilosantos.bookkeeper.statement.service.parser.StatementText;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Suggests, for a statement line, the category the user last gave to the same merchant. */
public final class CategorySuggester {

    private static final int MAX_KEY_LENGTH = 255;
    private static final Pattern INSTALLMENT = Pattern.compile(" - PARCELA \\d+/\\d+$");
    private static final Pattern MONTH = Pattern.compile("\\b(JAN|FEV|MAR|ABR|MAI|JUN|JUL|AGO|SET|OUT|NOV|DEZ)/\\d{2,4}\\b");

    private final Map<String, Long> categoryByKey = new HashMap<>();

    /** @param history oldest first, so the latest choice wins */
    public CategorySuggester(List<CategorizedRecord> history) {
        for (CategorizedRecord record : history) {
            remember(merchantKey(record.description()), record.categoryId());
            remember(record.merchantKey(), record.categoryId());
        }
    }

    private void remember(String key, Long categoryId) {
        if (key != null) {
            categoryByKey.put(key, categoryId);
        }
    }

    /** The whole description first: {@code IOF de "X"} may have its own category, else it follows X's. */
    public Long suggest(String description, String counterparty) {
        Long byDescription = categoryByKey.get(merchantKey(description));
        return byDescription != null ? byDescription : categoryByKey.get(merchantKey(counterparty));
    }

    /**
     * What stays the same every time a merchant shows up: letters without accents, case or punctuation, without
     * the installment, the month and any later word holding digits (order codes, dates). {@code null} if nothing is left.
     */
    public static String merchantKey(String text) {
        if (text == null) {
            return null;
        }
        String cleaned = INSTALLMENT.matcher(StatementText.normalize(text)).replaceFirst("");
        cleaned = MONTH.matcher(cleaned).replaceAll("").replaceAll("[^A-Z0-9]+", " ").trim();
        String key = cleaned.replaceAll(" [A-Z]*\\d[A-Z0-9]*", "");
        if (key.isEmpty()) {
            return null;
        }
        return key.length() > MAX_KEY_LENGTH ? key.substring(0, MAX_KEY_LENGTH) : key;
    }
}
