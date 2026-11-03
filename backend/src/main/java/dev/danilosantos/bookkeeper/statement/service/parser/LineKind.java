package dev.danilosantos.bookkeeper.statement.service.parser;

/**
 * What a statement line most likely is. Only {@link #REGULAR} lines are real spending/income; the others move
 * money the user already owns (between their own accounts, into/out of investments, or paying a credit card bill
 * whose purchases are tracked on their own), so importing them would count the same money twice.
 */
public enum LineKind {
    REGULAR,
    OWN_TRANSFER,
    INVESTMENT,
    CARD_BILL
}
