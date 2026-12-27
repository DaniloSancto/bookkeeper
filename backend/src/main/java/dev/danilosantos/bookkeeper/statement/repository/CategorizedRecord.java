package dev.danilosantos.bookkeeper.statement.repository;

/**
 * A category the user gave to an expense or income.
 *
 * @param merchantKey what the bank called it, when the record came from a statement; else {@code null}
 */
public record CategorizedRecord(String description, String merchantKey, Long categoryId) {
}
