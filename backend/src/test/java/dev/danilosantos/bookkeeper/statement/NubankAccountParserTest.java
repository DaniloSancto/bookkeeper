package dev.danilosantos.bookkeeper.statement;

import dev.danilosantos.bookkeeper.expense.entity.PaymentType;
import dev.danilosantos.bookkeeper.statement.service.parser.Bank;
import dev.danilosantos.bookkeeper.statement.service.parser.LineKind;
import dev.danilosantos.bookkeeper.statement.service.parser.LineType;
import dev.danilosantos.bookkeeper.statement.service.parser.NubankAccountParser;
import dev.danilosantos.bookkeeper.statement.service.parser.ParsedLine;
import dev.danilosantos.bookkeeper.statement.service.parser.ParsedStatement;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class NubankAccountParserTest {

    private final NubankAccountParser parser = new NubankAccountParser();
    private final String text = Fixtures.text("nubank-account.txt");

    @Test
    void recognizesOnlyNubankStatements() {
        assertThat(parser.supports(text)).isTrue();
        assertThat(parser.supports(Fixtures.text("santander-account.txt"))).isFalse();
    }

    @Test
    void readsPeriodAndTotals() {
        ParsedStatement statement = parser.parse(text);

        assertThat(statement.bank()).isEqualTo(Bank.NUBANK);
        assertThat(statement.periodStart()).isEqualTo(LocalDate.of(2026, 9, 1));
        assertThat(statement.periodEnd()).isEqualTo(LocalDate.of(2026, 9, 30));
        assertThat(statement.statementIn()).isEqualByComparingTo("1350.00");
        assertThat(statement.statementOut()).isEqualByComparingTo("1300.00");
        assertThat(statement.reconciled()).isTrue();
    }

    @Test
    void extractsEveryMovementAcrossPageBreaks() {
        ParsedStatement statement = parser.parse(text);

        assertThat(statement.lines())
                .extracting(ParsedLine::date, ParsedLine::type, ParsedLine::amount, ParsedLine::description,
                        ParsedLine::counterparty, ParsedLine::paymentType, ParsedLine::kind)
                .containsExactly(
                        tuple(LocalDate.of(2026, 9, 1), LineType.INCOME, new BigDecimal("1000.00"),
                                "Transferência recebida pelo Pix - MARIA TESTE EXEMPLO", "MARIA TESTE EXEMPLO",
                                null, LineKind.OWN_TRANSFER),
                        tuple(LocalDate.of(2026, 9, 1), LineType.INCOME, new BigDecimal("200.00"),
                                "Transferência Recebida - Joao Ficticio Silva", "Joao Ficticio Silva",
                                null, LineKind.REGULAR),
                        tuple(LocalDate.of(2026, 9, 1), LineType.EXPENSE, new BigDecimal("1000.00"),
                                "Aplicação RDB", null, null, LineKind.INVESTMENT),
                        tuple(LocalDate.of(2026, 9, 5), LineType.EXPENSE, new BigDecimal("80.00"),
                                "Pagamento de fatura", null, null, LineKind.CARD_BILL),
                        tuple(LocalDate.of(2026, 9, 5), LineType.EXPENSE, new BigDecimal("40.00"),
                                "Transferência enviada pelo Pix - Padaria Imaginaria", "Padaria Imaginaria",
                                PaymentType.PIX, LineKind.REGULAR),
                        tuple(LocalDate.of(2026, 9, 12), LineType.INCOME, new BigDecimal("150.00"),
                                "Resgate RDB", null, null, LineKind.INVESTMENT),
                        tuple(LocalDate.of(2026, 9, 12), LineType.EXPENSE, new BigDecimal("30.00"),
                                "Débito em conta", null, PaymentType.DEBIT, LineKind.REGULAR),
                        tuple(LocalDate.of(2026, 9, 12), LineType.EXPENSE, new BigDecimal("150.00"),
                                "Transferência enviada pelo Pix - Maria Teste Exemplo", "Maria Teste Exemplo",
                                PaymentType.PIX, LineKind.OWN_TRANSFER));
    }

    @Test
    void flagsAStatementWhoseLinesDoNotAddUpToItsTotals() {
        ParsedStatement statement = parser.parse(text.replace("Total de saídas - 120,00", "Total de saídas - 125,00"));

        assertThat(statement.reconciled()).isFalse();
        assertThat(statement.statementOut()).isEqualByComparingTo("1305.00");
        assertThat(statement.parsedOut()).isEqualByComparingTo("1300.00");
    }
}
