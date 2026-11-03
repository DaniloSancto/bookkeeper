package dev.danilosantos.bookkeeper.statement;

import dev.danilosantos.bookkeeper.expense.entity.PaymentType;
import dev.danilosantos.bookkeeper.statement.service.parser.Bank;
import dev.danilosantos.bookkeeper.statement.service.parser.LineKind;
import dev.danilosantos.bookkeeper.statement.service.parser.LineType;
import dev.danilosantos.bookkeeper.statement.service.parser.ParsedLine;
import dev.danilosantos.bookkeeper.statement.service.parser.ParsedStatement;
import dev.danilosantos.bookkeeper.statement.service.parser.SantanderAccountParser;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class SantanderAccountParserTest {

    private final SantanderAccountParser parser = new SantanderAccountParser();
    private final String text = Fixtures.text("santander-account.txt");

    @Test
    void recognizesOnlySantanderStatements() {
        assertThat(parser.supports(text)).isTrue();
        assertThat(parser.supports(Fixtures.text("nubank-account.txt"))).isFalse();
    }

    @Test
    void readsPeriodAndTotals() {
        ParsedStatement statement = parser.parse(text);

        assertThat(statement.bank()).isEqualTo(Bank.SANTANDER);
        assertThat(statement.periodStart()).isEqualTo(LocalDate.of(2026, 9, 1));
        assertThat(statement.periodEnd()).isEqualTo(LocalDate.of(2026, 9, 30));
        assertThat(statement.statementIn()).isEqualByComparingTo("3000.51");
        assertThat(statement.statementOut()).isEqualByComparingTo("1333.27");
        assertThat(statement.reconciled()).isTrue();
    }

    @Test
    void extractsEveryMovementUsingThePurchaseDateForDebitCard() {
        ParsedStatement statement = parser.parse(text);

        assertThat(statement.lines())
                .extracting(ParsedLine::date, ParsedLine::type, ParsedLine::amount, ParsedLine::description,
                        ParsedLine::counterparty, ParsedLine::paymentType, ParsedLine::kind)
                .containsExactly(
                        tuple(LocalDate.of(2026, 9, 1), LineType.INCOME, new BigDecimal("2500.00"),
                                "LIQUIDO DE VENCIMENTO EMPRESA FICTICIA S/A", null, null, LineKind.REGULAR),
                        tuple(LocalDate.of(2026, 9, 1), LineType.EXPENSE, new BigDecimal("1000.00"),
                                "PIX ENVIADO - Maria Teste Exemplo", "Maria Teste Exemplo", PaymentType.PIX,
                                LineKind.OWN_TRANSFER),
                        tuple(LocalDate.of(2026, 9, 1), LineType.EXPENSE, new BigDecimal("45.90"),
                                "PIX ENVIADO - Padaria Imaginaria Ltda", "Padaria Imaginaria Ltda", PaymentType.PIX,
                                LineKind.REGULAR),
                        tuple(LocalDate.of(2026, 9, 1), LineType.EXPENSE, new BigDecimal("0.38"),
                                "IOF ADICIONAL - AUTOMATICO PERIODO: 01/08 A 31/08/26", null, null, LineKind.REGULAR),
                        tuple(LocalDate.of(2026, 8, 31), LineType.EXPENSE, new BigDecimal("100.00"),
                                "POSTO FICTICIO", "POSTO FICTICIO", PaymentType.DEBIT, LineKind.REGULAR),
                        tuple(LocalDate.of(2026, 9, 8), LineType.INCOME, new BigDecimal("500.00"),
                                "PIX RECEBIDO - Maria Teste Exemplo", "Maria Teste Exemplo", null,
                                LineKind.OWN_TRANSFER),
                        tuple(LocalDate.of(2026, 9, 8), LineType.INCOME, new BigDecimal("0.51"),
                                "REMUNERACAO APLICACAO AUTOMATICA", null, null, LineKind.REGULAR),
                        tuple(LocalDate.of(2026, 9, 6), LineType.EXPENSE, new BigDecimal("30.00"),
                                "MERCADO EXEMPLO", "MERCADO EXEMPLO", PaymentType.DEBIT, LineKind.REGULAR),
                        tuple(LocalDate.of(2026, 9, 6), LineType.EXPENSE, new BigDecimal("30.00"),
                                "MERCADO EXEMPLO", "MERCADO EXEMPLO", PaymentType.DEBIT, LineKind.REGULAR),
                        tuple(LocalDate.of(2026, 9, 24), LineType.EXPENSE, new BigDecimal("123.00"),
                                "PIX ENVIADO - Loja Marketplace", "Loja Marketplace", PaymentType.PIX,
                                LineKind.REGULAR),
                        tuple(LocalDate.of(2026, 9, 24), LineType.EXPENSE, new BigDecimal("3.99"),
                                "JUROS SALDO UTILIZ ATE LIMITE PERIODO: 26/08 A 25/09/26", null, null,
                                LineKind.REGULAR));
    }

    @Test
    void keepsTheSameDayMovementsDistinguishableByDocumentNumber() {
        ParsedStatement statement = parser.parse(text);

        assertThat(statement.lines().get(7).statementText()).isNotEqualTo(statement.lines().get(8).statementText());
    }

    @Test
    void datesAPurchaseFromDecemberPostedInJanuaryInThePreviousYear() {
        String january = """
                EXTRATO CONSOLIDADO INTELIGENTE
                janeiro/2027
                Nome
                MARIA TESTE EXEMPLO
                (+) Total de Créditos 0,00
                (-) Total de Débitos 10,00
                Movimentação
                SALDO EM 31/12 15,00
                02/01 DEBITO VISA ELECTRON BRASIL
                30/12 LOJA FICTICIA
                123456 10,00- 5,00
                SALDO EM 31/01 5,00
                """;

        ParsedStatement statement = parser.parse(january);

        assertThat(statement.periodStart()).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(statement.lines()).singleElement()
                .extracting(ParsedLine::date).isEqualTo(LocalDate.of(2026, 12, 30));
        assertThat(statement.reconciled()).isTrue();
    }
}
