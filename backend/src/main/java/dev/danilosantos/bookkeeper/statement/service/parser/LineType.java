package dev.danilosantos.bookkeeper.statement.service.parser;

/** Money out of the account becomes an expense; money in becomes an income. */
public enum LineType {
    EXPENSE,
    INCOME
}
