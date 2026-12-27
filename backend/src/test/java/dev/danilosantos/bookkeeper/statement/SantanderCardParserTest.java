package dev.danilosantos.bookkeeper.statement;

import dev.danilosantos.bookkeeper.expense.entity.PaymentType;
import dev.danilosantos.bookkeeper.statement.service.parser.Bank;
import dev.danilosantos.bookkeeper.statement.service.parser.LineKind;
import dev.danilosantos.bookkeeper.statement.service.parser.LineType;
import dev.danilosantos.bookkeeper.statement.service.parser.ParsedLine;
import dev.danilosantos.bookkeeper.statement.service.parser.ParsedStatement;
import dev.danilosantos.bookkeeper.statement.service.parser.SantanderAccountParser;
import dev.danilosantos.bookkeeper.statement.service.parser.SantanderCardParser;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class SantanderCardParserTest {

    private final SantanderCardParser parser = new SantanderCardParser();
    private final String text = Fixtures.text("santander-card.txt");

    @Test
    void billAndAccountStatementAreNeverMistakenForEachOther() {
        assertThat(parser.supports(text)).isTrue();
        assertThat(new SantanderAccountParser().supports(text)).isFalse();
        assertThat(parser.supports(Fixtures.text("santander-account.txt"))).isFalse();
        assertThat(parser.supports(Fixtures.text("nubank-card.txt"))).isFalse();
    }

    @Test
    void readsPeriodAndReconcilesWithTheBillTotals() {
        ParsedStatement bill = parser.parse(text);

        assertThat(bill.bank()).isEqualTo(Bank.SANTANDER);
        assertThat(bill.periodStart()).isEqualTo(LocalDate.of(2026, 10, 27));
        assertThat(bill.periodEnd()).isEqualTo(LocalDate.of(2026, 11, 24));
        assertThat(bill.statementIn()).isEqualByComparingTo("95.00");
        assertThat(bill.statementOut()).isEqualByComparingTo("214.99");
        assertThat(bill.reconciled()).isTrue();
    }

    @Test
    void extractsEveryChargeAndCreditExceptTheZeroedOnes() {
        assertThat(parser.parse(text).lines())
                .extracting(ParsedLine::date, ParsedLine::type, ParsedLine::amount, ParsedLine::description,
                        ParsedLine::counterparty, ParsedLine::paymentType, ParsedLine::kind)
                .containsExactly(
                        tuple(LocalDate.of(2026, 10, 31), LineType.INCOME, new BigDecimal("80.00"),
                                "PAGAMENTO DE FATURA-INTERNET", null, null, LineKind.CARD_BILL),
                        tuple(LocalDate.of(2026, 11, 2), LineType.INCOME, new BigDecimal("15.00"),
                                "ESTORNO LOJA EXEMPLO", "ESTORNO LOJA EXEMPLO", null, LineKind.REGULAR),
                        tuple(LocalDate.of(2026, 11, 5), LineType.EXPENSE, new BigDecimal("9.99"),
                                "SEGURO FICTICIO- NOV/26", "SEGURO FICTICIO- NOV/26", PaymentType.CREDIT,
                                LineKind.REGULAR),
                        tuple(LocalDate.of(2026, 11, 8), LineType.EXPENSE, new BigDecimal("150.00"),
                                "LOJA PARCELADA - Parcela 2/6", "LOJA PARCELADA", PaymentType.CREDIT,
                                LineKind.REGULAR),
                        tuple(LocalDate.of(2026, 11, 10), LineType.EXPENSE, new BigDecimal("55.00"),
                                "ASSINATURA EXTERIOR", "ASSINATURA EXTERIOR", PaymentType.CREDIT, LineKind.REGULAR));
    }

    @Test
    void aMissedLineDoesNotReconcile() {
        String missing = text.replace(" 05/11 SEGURO FICTICIO- NOV/26 9,99\n", "");

        assertThat(parser.parse(missing).reconciled()).isFalse();
    }

    @Test
    void theInstallmentNumberIsPartOfTheTextSoTheNextOneIsNotADuplicate() {
        assertThat(parser.parse(text).lines().get(3).statementText()).contains("2/6");
    }

    @Test
    void decemberPurchasesOnAJanuaryBillBelongToThePreviousYear() {
        String january = text.replace("Esta Fatura 27/10/26 a 24/11/26", "Esta Fatura 27/12/26 a 24/01/27")
                .replace(" 05/11 SEGURO", " 28/12 SEGURO").replace("2 08/11", "2 08/01");

        assertThat(parser.parse(january).lines()).extracting(ParsedLine::date)
                .contains(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 8));
    }
}
