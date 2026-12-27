package dev.danilosantos.bookkeeper.statement;

import dev.danilosantos.bookkeeper.expense.entity.PaymentType;
import dev.danilosantos.bookkeeper.statement.service.parser.Bank;
import dev.danilosantos.bookkeeper.statement.service.parser.LineKind;
import dev.danilosantos.bookkeeper.statement.service.parser.LineType;
import dev.danilosantos.bookkeeper.statement.service.parser.NubankAccountParser;
import dev.danilosantos.bookkeeper.statement.service.parser.NubankCardParser;
import dev.danilosantos.bookkeeper.statement.service.parser.ParsedLine;
import dev.danilosantos.bookkeeper.statement.service.parser.ParsedStatement;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class NubankCardParserTest {

    private final NubankCardParser parser = new NubankCardParser();
    private final String text = Fixtures.text("nubank-card.txt");

    @Test
    void billAndAccountStatementAreNeverMistakenForEachOther() {
        assertThat(parser.supports(text)).isTrue();
        assertThat(new NubankAccountParser().supports(text)).isFalse();
        assertThat(parser.supports(Fixtures.text("nubank-account.txt"))).isFalse();
        assertThat(parser.supports(Fixtures.text("santander-card.txt"))).isFalse();
    }

    @Test
    void readsPeriodAndReconcilesWithTheBillTotal() {
        ParsedStatement bill = parser.parse(text);

        assertThat(bill.bank()).isEqualTo(Bank.NUBANK);
        assertThat(bill.periodStart()).isEqualTo(LocalDate.of(2026, 11, 5));
        assertThat(bill.periodEnd()).isEqualTo(LocalDate.of(2026, 12, 5));
        assertThat(bill.statementIn()).isEqualByComparingTo("540.00");
        assertThat(bill.statementOut()).isEqualByComparingTo("1685.03");
        assertThat(bill.reconciled()).isTrue();
    }

    @Test
    void extractsPurchasesInstallmentsRefundsAndThePreviousBillPayment() {
        assertThat(parser.parse(text).lines())
                .extracting(ParsedLine::date, ParsedLine::type, ParsedLine::amount, ParsedLine::description,
                        ParsedLine::counterparty, ParsedLine::paymentType, ParsedLine::kind)
                .containsExactly(
                        purchase(5, "100.00", "Escola Ficticia - Parcela 3/12", "Escola Ficticia"),
                        purchase(7, "12.50", "Cafe Imaginario", "Cafe Imaginario"),
                        purchase(7, "12.50", "Cafe Imaginario", "Cafe Imaginario"),
                        purchase(10, "58.00", "Assinatura* Exemplo", "Assinatura* Exemplo"),
                        purchase(10, "2.03", "IOF de \"Assinatura* Exemplo\"", "Assinatura* Exemplo"),
                        tuple(LocalDate.of(2026, 11, 12), LineType.INCOME, new BigDecimal("40.00"),
                                "Estorno de \"Loja Exemplo\"", "Loja Exemplo", null, LineKind.REGULAR),
                        purchase(23, "1200.00", "Mercado Exemplo", "Mercado Exemplo"),
                        tuple(LocalDate.of(2026, 11, 5), LineType.INCOME, new BigDecimal("500.00"),
                                "Pagamento em 05 NOV", null, null, LineKind.CARD_BILL),
                        purchase(5, "90.00", "Parcelamento de Compra \"Software Imaginario Inc\" - Parcela 3/3",
                                "Software Imaginario Inc"),
                        purchase(18, "210.00", "LOJA DE MATERIAIS LTDA", "LOJA DE MATERIAIS LTDA"));
    }

    private static org.assertj.core.groups.Tuple purchase(int day, String amount, String description,
                                                          String merchant) {
        return tuple(LocalDate.of(2026, 11, day), LineType.EXPENSE, new BigDecimal(amount), description, merchant,
                PaymentType.CREDIT, LineKind.REGULAR);
    }

    @Test
    void theInstallmentNumberIsPartOfTheTextSoTheNextOneIsNotADuplicate() {
        assertThat(parser.parse(text).lines().getFirst().statementText()).contains("Parcela 3/12");
    }

    @Test
    void aMissedLineDoesNotReconcile() {
        String missing = text.replace("23 NOV •••• 1111 Mercado Exemplo R$ 1.200,00\n", "");

        assertThat(parser.parse(missing).reconciled()).isFalse();
    }

    @Test
    void anUnpaidPreviousBalanceIsNotCountedAsNewSpending() {
        String partlyPaid = text.replace("−R$ 500,00", "−R$ 300,00").replace("a pagar R$ 1.645,03", "a pagar R$ 1.845,03");

        ParsedStatement bill = parser.parse(partlyPaid);

        assertThat(bill.statementOut()).isEqualByComparingTo("1685.03");
        assertThat(bill.reconciled()).isTrue();
    }

    @Test
    void decemberPurchasesOnAJanuaryBillBelongToThePreviousYear() {
        String january = text.replace("FATURA 14 DEZ 2026 EMISSÃO E ENVIO 05 DEZ 2026",
                        "FATURA 14 JAN 2027 EMISSÃO E ENVIO 05 JAN 2027")
                .replace("05 NOV a 05 DEZ", "05 DEZ a 05 JAN")
                .replace("23 NOV", "23 DEZ").replace("12 NOV", "02 JAN");

        ParsedStatement bill = parser.parse(january);

        assertThat(bill.periodStart()).isEqualTo(LocalDate.of(2026, 12, 5));
        assertThat(bill.periodEnd()).isEqualTo(LocalDate.of(2027, 1, 5));
        assertThat(bill.lines()).extracting(ParsedLine::date)
                .contains(LocalDate.of(2026, 12, 23), LocalDate.of(2027, 1, 2));
    }
}
